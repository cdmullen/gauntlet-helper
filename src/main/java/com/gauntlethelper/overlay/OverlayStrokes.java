/*
 * BSD 2-Clause License
 *
 * Copyright (c) 2026, cdmullen
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package com.gauntlethelper.overlay;

import java.awt.*;
import net.runelite.client.util.*;

/** The fixed outline widths the overlays share; a stroke whose width is a setting is built where it is drawn. */
final class OverlayStrokes
{
	static final Stroke THIN = new BasicStroke(1);
	static final Stroke MEDIUM = new BasicStroke(2);

	private OverlayStrokes() { }

	/**
	 * Fills a shape with the color at fillAlpha (no fill at 0), then outlines it in the color with the stroke, and
	 * restores the color and stroke. The fill goes first, unlike OverlayUtil.renderPolygon, so the outline stays on top.
	 */
	static void fillAndOutline(Graphics2D graphics, Shape shape, Color color, int fillAlpha, Stroke stroke)
	{
		Color oldColor = graphics.getColor();
		Stroke oldStroke = graphics.getStroke();
		if (fillAlpha > 0)
		{
			graphics.setColor(ColorUtil.colorWithAlpha(color, fillAlpha));
			graphics.fill(shape);
		}
		graphics.setColor(color);
		graphics.setStroke(stroke);
		graphics.draw(shape);
		graphics.setStroke(oldStroke);
		graphics.setColor(oldColor);
	}
}
