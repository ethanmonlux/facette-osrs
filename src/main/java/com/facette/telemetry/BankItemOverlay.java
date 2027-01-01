package com.facette.telemetry;

import java.awt.Graphics2D;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

/** Writes the amounts on bank items and on the backpack beside the bank. */
final class BankItemOverlay extends WidgetItemOverlay
{
	private final BankList list;

	BankItemOverlay(BankList list)
	{
		this.list = list;
		showOnBank();
		drawAfterLayer(InterfaceID.Bankmain.BANKTAGS_DISPLAY_ITEMS);
		drawAfterLayer(InterfaceID.Bankside.ITEMS);
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem)
	{
		int parent = widgetItem.getWidget().getParentId();
		BankList.Label label = null;
		if (parent == InterfaceID.Bankside.ITEMS)
		{
			label = list.backpackLabel(widgetItem.getWidget().getIndex());
		}
		// showOnBank also covers the group storage, which is not this bank.
		else if (parent == InterfaceID.Bankmain.ITEMS
			|| parent == InterfaceID.Bankmain.BANKTAGS_DISPLAY_ITEMS)
		{
			label = list.bankLabel(itemId);
		}
		if (label != null)
		{
			graphics.setFont(FontManager.getRunescapeSmallFont());
			// At the bottom: the game writes how many there are at the top.
			BankPaint.label(graphics, label.text, widgetItem.getCanvasBounds(), label.color);
		}
	}
}
