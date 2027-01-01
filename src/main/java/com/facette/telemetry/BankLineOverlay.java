package com.facette.telemetry;

import java.awt.Dimension;
import java.awt.Graphics2D;
import net.runelite.api.Client;
import net.runelite.api.FontTypeFace;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.Text;

/** One line of text in place of the bank's title, where no item and no button is. */
final class BankLineOverlay extends Overlay
{
	private final Client client;
	private final BankList list;

	BankLineOverlay(Client client, BankList list)
	{
		this.client = client;
		this.list = list;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.MANUAL);
		drawAfterInterface(InterfaceID.BANKMAIN);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		String line = list.getLine();
		Widget title = client.getWidget(InterfaceID.Bankmain.TITLE);
		if (line == null || title == null || title.isHidden())
		{
			return null;
		}
		graphics.setFont(FontManager.getRunescapeBoldFont());
		if (graphics.getFontMetrics().stringWidth(line) + 4 > title.getWidth())
		{
			graphics.setFont(FontManager.getRunescapeSmallFont());
		}
		FontTypeFace font = title.getFont();
		String covered = title.getText();
		BankPaint.line(graphics, line, title.getBounds(), font == null || covered == null ? 0
			: font.getTextWidth(Text.removeTags(covered)), BankPaint.GOLD);
		return null;
	}
}
