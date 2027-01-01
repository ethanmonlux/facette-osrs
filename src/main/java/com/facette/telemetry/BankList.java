package com.facette.telemetry;

import java.awt.Color;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.BankTagsService;

/**
 * Shows a plan's list in the open bank. RuneLite's own Bank Tags hides what isn't on it, through one tag
 * that answers "is this still to be taken", and the overlays write the amounts. The tag is never saved.
 *
 * Bank Tags remembers which tab is open, this one too. So the player's own tag tab is noted when the list
 * opens over it, and opened again when the list ends, the bank closes or the plugin stops. With the
 * setting off nothing is read, neither the plan nor the bank. Client thread, except where it says otherwise.
 */
@Slf4j
final class BankList
{
	static final String TAG = "Facette list";

	/** The plugin's own setting, not in its panel: the player's tag tab while the list is open over it. */
	static final String RETURN_TO = "bankTabToReturnTo";

	static final long PACKED_MILLIS = 6_000L;

	private static final int OPTIONS =
		BankTagsService.OPTION_HIDE_TAG_NAME | BankTagsService.OPTION_NO_LAYOUT;

	// What the game's tab number says while potion storage is open.
	private static final int POTION_STORAGE = 15;

	/** A few words on an item. */
	static final class Label
	{
		final String text;
		final Color color;

		private Label(String text, Color color)
		{
			this.text = text;
			this.color = color;
		}
	}

	private final Client client;
	private final BooleanSupplier switchedOn;
	private final BankPlanSource source;
	private final BooleanSupplier backpackTakenAsEmpty;
	private final LongSupplier elapsedNanos;
	private final BankTagsService tags;
	private final BankSearch bankSearch;
	private final PluginManager plugins;
	private final ConfigManager settings;

	private boolean bankOpen;
	// Read by the publisher thread: the bank is open and can be seen.
	private volatile boolean planWanted;
	// Written by the publisher thread: how often it has looked for a plan.
	private volatile int looks;

	// The latest look: the plan, what it still takes from the bank by the bank's own ids, and the words.
	private String planId;
	private boolean contentsKnown;
	private Set<Integer> toTake = Collections.emptySet();
	private Map<Integer, Label> bankLabels = Collections.emptyMap();
	private Label[] backpackLabels = new Label[0];
	private String line;
	private boolean packed;
	private long packedAt;

	// What the bank was last built with.
	private Set<Integer> builtWith = Collections.emptySet();

	// Whether the list was the open tag at the last look, and for which plan.
	private boolean shown;
	private String shownPlan;
	// The plan whose list the player closed by hand.
	private String closedPlan;
	private boolean offHandled;
	// The bank closed, and the next tick gives the player's tab back.
	private boolean handBackDue;

	// The bank has just opened: the tag tab that came with it, which the list may still open over.
	private boolean opening;
	private boolean firstTick;
	private int looksAtOpening;
	private String tabAtOpening;

	// A fault ended the list for this run of the plugin.
	private boolean failed;

	/** @param backpackTakenAsEmpty what a backpack the client has not provided means, from the state */
	BankList(Client client, BooleanSupplier switchedOn, BankPlanSource source,
		BooleanSupplier backpackTakenAsEmpty, LongSupplier elapsedNanos, BankTagsService tags,
		BankSearch bankSearch, PluginManager plugins, ConfigManager settings)
	{
		this.client = Objects.requireNonNull(client, "client");
		this.switchedOn = switchedOn;
		this.source = source;
		this.backpackTakenAsEmpty = backpackTakenAsEmpty;
		this.elapsedNanos = elapsedNanos;
		this.tags = tags;
		this.bankSearch = bankSearch;
		this.plugins = plugins;
		this.settings = settings;
	}

	/** Looks for a newer plan, only while the setting is on and the bank is open. Publisher thread. */
	void refreshPlan()
	{
		if (planWanted && switchedOn.getAsBoolean())
		{
			source.refresh();
			looks++;
		}
	}

	/** Bank Tags asks this for each item in the bank. A placeholder has an id of its own, so never fits. */
	boolean isToTake(int itemId)
	{
		return toTake.contains(itemId);
	}

	/** The words on a bank item, by the id the bank holds, or null. */
	Label bankLabel(int itemId)
	{
		return bankLabels.get(itemId);
	}

	/** The words on a backpack slot, or null. */
	Label backpackLabel(int slot)
	{
		return slot >= 0 && slot < backpackLabels.length ? backpackLabels[slot] : null;
	}

	/** The line in the bank window, or null. */
	String getLine()
	{
		return line;
	}

	/** Forgets what it read and draws nothing, for when the login ends. The next tick does the rest. */
	void clear()
	{
		planId = null;
		contentsKnown = false;
		toTake = Collections.emptySet();
		bankLabels = Collections.emptyMap();
		backpackLabels = new Label[0];
		line = null;
		packed = false;
	}

	boolean hasFailed()
	{
		return failed;
	}

	/** Something in the list went wrong: nothing is drawn any more, and it isn't asked again. */
	void fail()
	{
		failed = true;
		clear();
	}

	/** The bank's window was just made, and Bank Tags has opened the tab it remembers. */
	void bankOpened()
	{
		if (!switchedOn.getAsBoolean())
		{
			return;
		}
		boolean wasOpen = bankOpen;
		bankOpen = true;
		planWanted = true;
		look();
		boolean ours = isOpen();
		if (ours && toTake.isEmpty())
		{
			// RuneLite was closed with the list open, so Bank Tags remembered it.
			handBack(true);
		}
		else if (ours)
		{
			// Bank Tags opened it itself, as a tag that can be changed. This one can't.
			tags.openBankTag(TAG, OPTIONS);
			noteShown();
		}
		if (!wasOpen || ours)
		{
			opening = true;
			firstTick = true;
			looksAtOpening = looks;
			tabAtOpening = isOn() && !isOpen() ? tags.getActiveTag() : null;
			openIfWanted();
		}
	}

	/** The bank is about to ask about every item, so the answers have to be right now. */
	void bankBuilds()
	{
		if (bankOpen && switchedOn.getAsBoolean())
		{
			look();
			builtWith = toTake;
		}
	}

	/** Once per client tick, before the next frame. */
	void tick()
	{
		if (!switchedOn.getAsBoolean())
		{
			if (!offHandled)
			{
				stop();
				offHandled = true;
			}
			return;
		}
		offHandled = false;
		Widget window = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		if (window == null)
		{
			if (bankOpen)
			{
				bankCloses();
			}
			// After a logout nothing is run: the tab stays noted, and the next bank gives it back.
			if (handBackDue && client.getGameState() == GameState.LOGGED_IN)
			{
				handBack(false);
			}
			handBackDue = false;
			return;
		}
		handBackDue = false;
		bankOpen = true;
		noticeClosedByHand();
		firstTick = false;
		planWanted = !window.isHidden();
		if (!planWanted)
		{
			clear();
			return;
		}
		look();
		if (toTake.isEmpty())
		{
			if (shown || isRemembered())
			{
				handBack(isOn());
			}
		}
		else if (isOpen())
		{
			if (!toTake.equals(builtWith))
			{
				// Something was worn, dropped or eaten: the bank didn't change, so it isn't built again.
				bankSearch.layoutBank();
			}
			noteShown();
		}
		else
		{
			openIfWanted();
		}
		if (looks != looksAtOpening && (planId == null || contentsKnown))
		{
			opening = false;
		}
	}

	/**
	 * Before Bank Tags forgets which tag was open. The close button's own script is still running, and
	 * giving the tab back runs another, which the game doesn't allow inside it. So the next tick does that.
	 */
	void bankCloses()
	{
		noticeClosedByHand();
		shown = false;
		handBackDue = true;
		bankOpen = false;
		planWanted = false;
		opening = false;
		clear();
	}

	/** The setting went off or the plugin stops. */
	void stop()
	{
		handBack(bankOpen && isOn());
		bankOpen = false;
		planWanted = false;
		opening = false;
		clear();
	}

	private void noteShown()
	{
		shown = true;
		shownPlan = planId;
	}

	private void noticeClosedByHand()
	{
		if (!shown || isOpen())
		{
			return;
		}
		shown = false;
		// Bank Tags notes every choice. Still noting this one means that it was only switched off.
		if (isRemembered())
		{
			return;
		}
		forgetReturn();
		// Another plugin may open its own tag as the bank opens, before the player can do anything.
		if (!firstTick || tags.getActiveTag() == null)
		{
			closedPlan = shownPlan;
		}
	}

	private void openIfWanted()
	{
		if (toTake.isEmpty() || planId.equals(closedPlan) || !isOn() || isBusy())
		{
			return;
		}
		String active = tags.getActiveTag();
		if (active != null && !(opening && active.equals(tabAtOpening) && isPlayersOwnTab()))
		{
			return;
		}
		if (active != null)
		{
			settings.setConfiguration(FacetteCompanionConfig.GROUP, RETURN_TO, active);
		}
		else if (!isRemembered())
		{
			forgetReturn();
		}
		tags.openBankTag(TAG, OPTIONS);
		noteShown();
	}

	/**
	 * Opens the player's own tag tab again, or none when there was none.
	 *
	 * @param onScreen false leaves no tag open, only remembered: the bank closes, or Bank Tags is off
	 */
	private void handBack(boolean onScreen)
	{
		shown = false;
		if (!isOpen() && !isRemembered())
		{
			return;
		}
		String tab = settings.getConfiguration(FacetteCompanionConfig.GROUP, RETURN_TO);
		try
		{
			if (tab == null)
			{
				tags.closeBankTag();
			}
			else
			{
				tags.openBankTag(tab, BankTagsService.OPTION_ALLOW_MODIFICATIONS);
			}
		}
		catch (RuntimeException e)
		{
			// The tab is noted first. Only building the bank again can fail, such as after a logout.
			log.debug("Giving back the bank's tag tab failed", e);
		}
		if (!onScreen && tags instanceof BankTagsPlugin)
		{
			((BankTagsPlugin) tags).openTag(null, null);
		}
		forgetReturn();
	}

	private void forgetReturn()
	{
		if (settings.getConfiguration(FacetteCompanionConfig.GROUP, RETURN_TO) != null)
		{
			settings.unsetConfiguration(FacetteCompanionConfig.GROUP, RETURN_TO);
		}
	}

	private boolean isOn()
	{
		return tags instanceof Plugin && plugins.isPluginActive((Plugin) tags);
	}

	private boolean isOpen()
	{
		return TAG.equals(tags.getActiveTag());
	}

	private boolean isRemembered()
	{
		return TAG.equals(settings.getConfiguration(BankTagsPlugin.CONFIG_GROUP, "tab"));
	}

	// Other plugins open their filters with other options.
	private boolean isPlayersOwnTab()
	{
		return tags instanceof BankTagsPlugin
			&& ((BankTagsPlugin) tags).getOptions() == BankTagsService.OPTION_ALLOW_MODIFICATIONS;
	}

	// Potion storage, a search, or anything else being typed, which opening a tag would end.
	private boolean isBusy()
	{
		return client.getVarbitValue(VarbitID.BANK_CURRENTTAB) == POTION_STORAGE
			|| client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0;
	}

	private void look()
	{
		BankPlan plan = source.getPlan();
		BankContents contents = plan == null ? null : read(plan);
		planId = plan == null ? null : plan.getPlanId();
		contentsKnown = contents != null;
		toTake = new HashSet<>();
		bankLabels = new HashMap<>();
		backpackLabels = new Label[BankContents.BACKPACK_SLOTS];
		if (contents == null)
		{
			boolean stays = plan == null && packed
				&& elapsedNanos.getAsLong() - packedAt < PACKED_MILLIS * 1_000_000L;
			packed = stays;
			line = stays ? line : null;
			return;
		}
		BankWork work = new BankWork(plan, contents);
		for (BankWork.Task task : work.tasks)
		{
			if (task.isInBank())
			{
				int bankId = contents.bankIdOf(task.itemId);
				// Wanted both as a note and not: the one that a click gives now.
				if (toTake.add(bankId) || contents.isNote(task.itemId) == contents.asNotes)
				{
					bankLabels.put(bankId, takeLabel(task, contents));
				}
			}
			else
			{
				labelBackpack(task, contents);
			}
		}
		say(work);
	}

	private static Label takeLabel(BankWork.Task task, BankContents contents)
	{
		int amount = Math.min(task.want.need, task.want.have);
		if (task.kind == BankWork.Kind.TAKE_TO_WEAR)
		{
			return new Label(amount > 1 ? "Wear " + shortNumber(amount) : "Wear", BankPaint.CYAN);
		}
		return new Label(shortNumber(amount) + (contents.isNote(task.itemId) ? " noted" : ""),
			BankPaint.GOLD);
	}

	// The first slots with the item that have no words yet: one to wear comes before its spares.
	private void labelBackpack(BankWork.Task task, BankContents contents)
	{
		boolean wear = task.kind == BankWork.Kind.WEAR;
		int need = task.want.need;
		Label label = wear ? new Label("Wear", BankPaint.CYAN)
			: new Label(need == task.want.have ? "back" : "-" + shortNumber(need), BankPaint.RED);
		int left = wear || contents.isStackable(task.itemId) ? 1 : need;
		for (int slot = 0; slot < contents.slots.length && left > 0; slot++)
		{
			if (contents.slots[slot] == task.itemId && backpackLabels[slot] == null)
			{
				backpackLabels[slot] = label;
				left--;
			}
		}
	}

	private void say(BankWork work)
	{
		int missing = work.shortages.size();
		boolean nowPacked = toTake.isEmpty() && missing == 0;
		if (nowPacked && !packed)
		{
			packedAt = elapsedNanos.getAsLong();
		}
		packed = nowPacked;
		line = nowPacked ? "All packed" : null;
		if (missing > 0)
		{
			BankWork.Shortage first = work.shortages.get(0);
			line = "Your bank is short: " + shortNumber(first.missing) + " " + itemName(first.itemId)
				+ (missing > 1 ? " and " + (missing - 1) + " more" : "");
		}
	}

	private String itemName(int itemId)
	{
		ItemComposition composition = client.getItemDefinition(itemId);
		String name = composition == null ? null : composition.getMembersName();
		return name == null || name.isEmpty() ? "of item " + itemId
			: Character.toLowerCase(name.charAt(0)) + name.substring(1);
	}

	/** Above 9,999 in thousands, rounded down: "15k". */
	static String shortNumber(int number)
	{
		return number > 9_999 ? number / 1_000 + "k" : Integer.toString(number);
	}

	/**
	 * What the player has, or null while the bank or the backpack is not known. A backpack the client has
	 * not provided is empty only when the exported state says so too.
	 */
	private BankContents read(BankPlan plan)
	{
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		ItemContainer backpack = client.getItemContainer(InventoryID.INV);
		if (bank == null || backpack == null && !backpackTakenAsEmpty.getAsBoolean())
		{
			return null;
		}
		BankContents contents = new BankContents();
		contents.asNotes = client.getVarbitValue(VarbitID.BANK_WITHDRAWNOTES) == 1;
		Set<Integer> bankIds = new HashSet<>();
		for (BankPlan.Item item : plan.getItems())
		{
			ItemComposition composition = client.getItemDefinition(item.id);
			markStackable(contents, item.id, composition);
			// A note can't be worn, so one named to wear stays something the bank doesn't have.
			if (!item.worn && composition != null && composition.getNote() != -1
				&& composition.getLinkedNoteId() != -1)
			{
				contents.markNote(item.id, composition.getLinkedNoteId());
			}
			bankIds.add(contents.bankIdOf(item.id));
		}
		for (Item item : bank.getItems())
		{
			if (item != null && item.getQuantity() > 0 && bankIds.contains(item.getId())
				&& item.getId() != ItemID.BANK_FILLER && !isPlaceholder(item.getId()))
			{
				contents.putInBank(item.getId(), item.getQuantity());
			}
		}
		Item[] carried = backpack == null ? new Item[0] : backpack.getItems();
		for (int slot = 0; slot < Math.min(carried.length, BankContents.BACKPACK_SLOTS); slot++)
		{
			Item item = carried[slot];
			if (item != null && item.getId() >= 0 && item.getQuantity() > 0)
			{
				contents.putInBackpack(slot, item.getId(), item.getQuantity());
				markStackable(contents, item.getId(), client.getItemDefinition(item.getId()));
			}
		}
		// Missing for a character that has worn nothing since login, so this one can be empty.
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		for (Item item : worn == null ? new Item[0] : worn.getItems())
		{
			if (item != null && item.getId() >= 0)
			{
				contents.wear(item.getId(), item.getQuantity());
			}
		}
		return contents;
	}

	private boolean isPlaceholder(int itemId)
	{
		ItemComposition composition = client.getItemDefinition(itemId);
		return composition != null && composition.getPlaceholderTemplateId() != -1;
	}

	private static void markStackable(BankContents contents, int itemId, ItemComposition composition)
	{
		if (composition != null && composition.isStackable())
		{
			contents.markStackable(itemId);
		}
	}
}
