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

package com.gauntlethelper.guidance;

import com.gauntlethelper.game.*;
import java.util.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.coords.*;
import net.runelite.api.gameval.ObjectID;

/**
 * Scene observation for Guidance: sorts loaded objects into
 * Guidance.objects, the tool storage and the barriers, rescans the whole scene, and pauses guidance when the
 * target object or enemy goes. The object fields stay on Guidance, where the overlays and the other helpers read
 * them.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class ObjectObserver
{
	/** The guided objects' kinds, by Corrupted id. */
	private static final Map<Integer, ObjectKind> KINDS = Map.ofEntries(
			Map.entry(ObjectID.GAUNTLET_ROCK_HM, ObjectKind.ORE),
			Map.entry(ObjectID.GAUNTLET_TREE_HM, ObjectKind.BARK),
			Map.entry(ObjectID.GAUNTLET_FIBRE_HM, ObjectKind.LINUM_TIRINUM),
			Map.entry(ObjectID.GAUNTLET_HERB_HM, ObjectKind.GRYM_LEAVES),
			Map.entry(ObjectID.GAUNTLET_POND_HM, ObjectKind.FISH),
			Map.entry(ObjectID.GAUNTLET_SINGING_BOWL_HM, ObjectKind.BOWL),
			Map.entry(ObjectID.GAUNTLET_RANGE_HM, ObjectKind.RANGE),
			Map.entry(ObjectID.GAUNTLET_SINK_HM, ObjectKind.WATER),
			Map.entry(ObjectID.PRIF_GAUNTLET_DOOR_WALL_UNLIT_01_HM, ObjectKind.DOOR),
			Map.entry(ObjectID.PRIF_GAUNTLET_DOOR_WALL_UNLIT_02_HM, ObjectKind.DOOR),
			Map.entry(ObjectID.PRIF_GAUNTLET_DOOR_WALL_LIT_01_HM, ObjectKind.PASSAGE),
			Map.entry(ObjectID.PRIF_GAUNTLET_DOOR_WALL_LIT_02_HM, ObjectKind.PASSAGE));

	private final Guidance guidance;
	private final GuidanceState targeting;

	/** Forgets the scanned objects and what was chosen from them (attempt reset and scan). */
	void clear()
	{
		guidance.objects.clear();
		guidance.toolStorage = null;
		guidance.barriers.clear();
		guidance.tour.clear();
		// The scanned objects are new, so the held door and ground target go too; next cues stay until update.
		targeting.clearTask();
		targeting.groundTarget = null;
		targeting.heldDoor = null;
		guidance.attempt.clearAtHome();
		guidance.orientation.clearOpeningOrientationWait();
	}

	void add(TileObject object)
	{
		if (object == null)
			return;
		int id = GauntletIds.object(object.getId());
		ObjectKind kind = KINDS.get(id);
		// The tool storage and the barriers stay out of the route/map object set: only the sceptre-recovery cue targets
		// the one, and only the ready-for-Hunllef cue the others.
		if (kind != null)
			guidance.objects.put(object, kind);
		else if (id == ObjectID.GAUNTLET_TOOLS_HM)
			guidance.toolStorage = object;
		else if ((id == ObjectID.GAUNTLET_BLOCKADE_ENTER_HM || id == ObjectID.GAUNTLET_BLOCKADE_HM) && !guidance.barriers.contains(object))
			guidance.barriers.add(object);
	}

	void remove(TileObject object)
	{
		WorldPoint removed = object.getWorldLocation();
		if (guidance.client.getGameState() != GameState.LOADING)
		{
			guidance.gauntletMap.removeObject(removed, guidance.client.getTickCount());
			guidance.harvests.recordGone(object, guidance.objects.get(object));
		}
		guidance.objects.remove(object);
		guidance.barriers.remove(object);
		if (object == guidance.toolStorage)
			guidance.toolStorage = null;
		if (object == targeting.target)
			guidance.pauseGuidance();
	}

	void scan()
	{
		clear();
		WorldView view = guidance.client.getTopLevelWorldView();
		if (view == null || view.getScene() == null)
			return;
		Tile[][] tiles = view.getScene().getTiles()[view.getPlane()];
		for (Tile[] column : tiles)
		{
			for (Tile tile : column)
			{
				if (tile == null)
					continue;
				for (GameObject object : tile.getGameObjects())
					guidance.add(object);
				guidance.add(tile.getWallObject());
				guidance.add(tile.getDecorativeObject());
				guidance.add(tile.getGroundObject());
			}
		}
	}

	void recordNpcDeath(NPC npc)
	{
		forgetTarget(npc);
		guidance.mapObserver.recordNpcDeath(npc);
	}

	void recordNpcUnloaded(NPC npc)
	{
		forgetTarget(npc);
		guidance.mapObserver.recordNpcUnloaded(npc);
	}

	/** An NPC that died or left the scene stops being the side enemy, and as the task's enemy pauses guidance. */
	private void forgetTarget(NPC npc)
	{
		if (npc == targeting.sideEnemyTarget)
			targeting.sideEnemyTarget = null;
		if (npc == targeting.enemyTarget)
			guidance.pauseGuidance();
	}
}
