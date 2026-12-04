/*
 * BSD 2-Clause License
 *
 * Copyright (c) 2026, cdmullen
 * Copyright (c) 2024, LlemonDuck
 * Copyright (c) 2024, powerus117
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package com.gauntlethelper.history;

import com.gauntlethelper.*;
import com.gauntlethelper.config.*;
import java.awt.*;
import java.util.*;
import javax.inject.*;
import net.runelite.api.*;
import net.runelite.client.ui.overlay.*;
import net.runelite.client.ui.overlay.components.*;

/**
 * Setting Performance overlay: the last finished Hunllef fight's stats, in the Gauntlet lobby only and until the next fight
 * starts, so never while fighting. Its lines are RLCG Performance Tracker's.
 */
@Singleton
public class PerformanceOverlay extends OverlayPanel
{
	private static final int LOBBY_REGION = 12127;

	private final Client client;
	private final GauntletHelperConfig config;
	private final RunHistory history;

	@Inject
	public PerformanceOverlay(GauntletHelperPlugin plugin, Client client, GauntletHelperConfig config, RunHistory history)
	{
		super(plugin);
		this.client = client;
		this.config = config;
		this.history = history;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		RunStats run = history.getLastRun();
		Player player = client.getLocalPlayer();
		if (!config.showPerformanceOverlay() || run == null || player == null || player.getWorldLocation().getRegionID() != LOBBY_REGION)
			return null;
		panelComponent.getChildren().add(TitleComponent.builder().text("Gauntlet Performance").build());
		buildLines(run, config.reportWrongAttacksAsLostTicks())
				.forEach((label, value) -> panelComponent.getChildren().add(LineComponent.builder().left(label).right(value.toString()).build()));
		return super.render(graphics);
	}

	static Map<String, Object> buildLines(RunStats run, boolean countWrongAttacks)
	{
		int lost = run.getLostTicks(countWrongAttacks);
		Map<String, Object> lines = new LinkedHashMap<>();
		lines.put("Total ticks", run.totalTicks);
		lines.put("Lost ticks", lost);
		lines.put("Used ticks", String.format("%.2f%%", 100.0 * (run.totalTicks - lost) / run.totalTicks));
		lines.put("Player attacks", run.playerAttacks);
		lines.put("Wrong off pray", run.wrongOffensivePrayer);
		lines.put("Wrong att style", run.wrongAttackStyle);
		lines.put("Hunllef attacks", run.hunllefAttacks);
		lines.put("Wrong def pray", run.wrongDefensivePrayer);
		lines.put("Hunllef stomps", run.hunllefStomps);
		lines.put("Tornado hits", run.tornadoHits);
		lines.put("Floor tile hits", run.floorTileHits);
		lines.put("Damage taken", run.damageTaken);
		lines.put("DPS taken", String.format("%.3f", run.getDps(run.damageTaken)));
		lines.put("DPS given", String.format("%.3f", run.getDps(run.damageDealt)));
		return lines;
	}
}
