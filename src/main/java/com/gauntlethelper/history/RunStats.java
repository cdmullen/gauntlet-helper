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

/**
 * One Hunllef fight's counts, saved as one JSON line: the field names are the saved format, so renaming one loses its
 * value in every saved run. The overlay and the report page work out efficiency and DPS from them.
 */
final class RunStats
{
	private static final double SECONDS_PER_TICK = 0.6;

	/** When the fight ended, in milliseconds since the epoch. */
	long date;
	/** Hunllef died; otherwise the player did. */
	boolean success;
	/** From entering the Gauntlet to the fight's first tick; 0 when unknown, as in runs saved without it. */
	int prepTicks;
	/** The fight alone. */
	int totalTicks;
	int lostTicks;
	int playerAttacks;
	int wrongOffensivePrayer;
	int wrongAttackStyle;
	/** The wrong-style attacks' own weapon speeds added up; never part of lostTicks, so the report can count them or not. */
	int wrongStyleTicks;
	int hunllefAttacks;
	int wrongDefensivePrayer;
	int hunllefStomps;
	int tornadoHits;
	int floorTileHits;
	int damageTaken;
	int damageDealt;

	/** The ticks shown as lost, never more than the fight had; report.html works it out the same way. */
	int getLostTicks(boolean countWrongAttacks)
	{
		return Math.min(totalTicks, lostTicks + (countWrongAttacks ? wrongStyleTicks : 0));
	}

	/** The percentage of the fight's ticks that weren't lost. */
	double getUsedPercent(boolean countWrongAttacks)
	{
		return 100.0 * (totalTicks - getLostTicks(countWrongAttacks)) / Math.max(1, totalTicks);
	}

	double getDps(int damage) { return damage / (totalTicks * SECONDS_PER_TICK); }
}
