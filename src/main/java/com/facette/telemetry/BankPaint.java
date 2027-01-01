package com.facette.telemetry;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** The text both bank overlays write. */
final class BankPaint
{
	static final Color GOLD = new Color(255, 200, 40);
	static final Color CYAN = new Color(60, 230, 255);
	static final Color RED = new Color(255, 80, 70);

	private static final Color PLATE = new Color(20, 16, 10);
	// Two of these leave room at the top of an item, where the game writes how many there are.
	private static final int LABEL_LINE = 10;

	private BankPaint()
	{
	}

	private static void text(Graphics2D graphics, String text, int x, int baseline, Color color)
	{
		graphics.setColor(Color.BLACK);
		graphics.drawString(text, x + 1, baseline + 1);
		graphics.setColor(color);
		graphics.drawString(text, x, baseline);
	}

	/**
	 * An item's label in its bottom left corner, on a dark strip so any item can be behind it. One that
	 * is wider than the item goes on two lines: the next item's label would cover the end of it, and
	 * "Wear 899" would read "Wear 89".
	 */
	static void label(Graphics2D graphics, String text, Rectangle area, Color color)
	{
		FontMetrics metrics = graphics.getFontMetrics();
		int bottom = area.y + area.height - 2;
		int space = text.indexOf(' ');
		if (space < 0 || metrics.stringWidth(text) + 5 <= area.width)
		{
			labelLine(graphics, text, area.x + 2, bottom, metrics.getAscent(), color);
			return;
		}
		labelLine(graphics, text.substring(0, space), area.x + 2, bottom - LABEL_LINE, LABEL_LINE, color);
		labelLine(graphics, text.substring(space + 1), area.x + 2, bottom, LABEL_LINE, color);
	}

	private static void labelLine(Graphics2D graphics, String text, int left, int bottom, int height,
		Color color)
	{
		graphics.setColor(withAlpha(PLATE, 190));
		graphics.fillRect(left, bottom - height, graphics.getFontMetrics().stringWidth(text) + 3, height);
		text(graphics, text, left + 1, bottom - 1, color);
	}

	/**
	 * One line on a dark strip in the middle of an area, never wider than it.
	 *
	 * @param covers how wide the strip is at least, to cover what is written there
	 */
	static void line(Graphics2D graphics, String text, Rectangle area, int covers, Color color)
	{
		FontMetrics metrics = graphics.getFontMetrics();
		String shown = text;
		for (int end = text.length() - 1; end > 0 && metrics.stringWidth(shown) + 4 > area.width; end--)
		{
			shown = text.substring(0, end) + "...";
		}
		int width = Math.min(area.width, Math.max(covers, metrics.stringWidth(shown)) + 4);
		int height = Math.min(area.height, metrics.getHeight());
		int top = area.y + (area.height - height) / 2;
		graphics.setColor(PLATE);
		graphics.fillRect(area.x + (area.width - width) / 2, top, width, height);
		text(graphics, shown, area.x + (area.width - metrics.stringWidth(shown)) / 2,
			top + (height - metrics.getHeight()) / 2 + metrics.getAscent() - 1, color);
	}

	private static Color withAlpha(Color color, int alpha)
	{
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
	}
}
