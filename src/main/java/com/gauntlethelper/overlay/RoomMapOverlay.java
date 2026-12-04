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

import com.gauntlethelper.*;
import com.gauntlethelper.config.*;
import com.gauntlethelper.game.*;
import com.gauntlethelper.guidance.*;
import com.gauntlethelper.map.*;
import com.gauntlethelper.plan.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.inject.*;
import net.runelite.client.game.*;
import net.runelite.client.ui.overlay.*;

/**
 * A 7x7 map of the dungeon's rooms, drawn only from what the plugin has observed: lit rooms and the lit doors between
 * them, the player's room, home, Hunllef's room, resource nodes seen in lit rooms and each lit room's demi-boss. An
 * unlit room shows only the public layout: the four guaranteed demi rooms red, the other edge and corner rooms orange,
 * the rest dark. Nothing inside an unlit room is ever drawn. The plan decides which resources stay marked and outlines
 * the task rooms with their route, all within the same rule (RoomMapGuide). GauntletMapStyle draws it, in Gauntlet Map's
 * tiles; this class decides when it shows and holds the rules for what a room may show.
 */
public class RoomMapOverlay extends Overlay
{
	static final Color UNLIT_ROOM = new Color(48, 48, 48);
	static final Color LIT_ROOM = new Color(122, 114, 100);
	static final Color GUARANTEED_DEMI_ROOM = new Color(170, 35, 35);
	static final Color POSSIBLE_DEMI_ROOM = new Color(205, 115, 30);
	static final Color HUNLLEF_ROOM = new Color(70, 22, 22);

	private final GauntletHelperPlugin plugin;
	private final GauntletHelperConfig config;
	private final Guidance guidance;
	private final ItemManager itemManager;

	@Inject
	public RoomMapOverlay(GauntletHelperPlugin plugin, GauntletHelperConfig config, Guidance guidance, ItemManager itemManager)
	{
		this.plugin = plugin;
		this.config = config;
		this.guidance = guidance;
		this.itemManager = itemManager;
		setPosition(OverlayPosition.TOP_LEFT);
		setLayer(OverlayLayer.UNDER_WIDGETS);
		setPriority(TopLeftStack.MAP_PRIORITY);
		setMovable(true);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.showRoomMap() || !plugin.arePrepCuesAllowed())
			return null;
		GauntletMap map = guidance.getGauntletMap();
		if (map == null || !map.isInitialized())
			return null;
		GauntletRoom currentRoom = guidance.getCurrentMapRoom();
		GauntletRoom playerRoom = getShownPlayerRoom(map, currentRoom);
		// The plan's parts stay hidden on the barrier's tiles, as in Hunllef's room, though the marker shows at home.
		boolean planShown = RoomMapGuide.isRouteShownWith(currentRoom);
		RoomMapGuide guide = planShown ? buildGuide() : RoomMapGuide.NONE;
		GauntletMapStyle.ItemIcons icons = planShown ? resource -> itemManager.getImage(resource.getItemId()) : null;
		return GauntletMapStyle.drawMap(graphics, map, playerRoom, plugin.getMode(), guide, icons, config);
	}

	/**
	 * The room the player is marked in. The map draws only during preparation, when the player is still on home's side of
	 * Hunllef's barrier, but the tiles just in front of the barrier fall inside Hunllef's room on the grid; a player
	 * counted there is marked at home.
	 */
	static GauntletRoom getShownPlayerRoom(GauntletMap map, GauntletRoom playerRoom)
	{
		if (playerRoom == null || !playerRoom.isHunllefRoom())
			return playerRoom;
		return map.getRoom(GauntletMap.HOME);
	}

	/** What the plan adds to the map this frame: which resources are still short, and the task rooms when shown. */
	private RoomMapGuide buildGuide()
	{
		boolean route = config.showRoomMapRoute();
		GauntletRoom destination = route ? guidance.getDestinationMapRoom() : null;
		GauntletRoom next = route && config.showNextTask() ? guidance.getNextMapRoom() : null;
		boolean resources = config.showRoomMapResources();
		return RoomMapGuide.of(resources ? plugin.getPlan() : null, config.hideCompletedMapResourceIcons(), destination, next);
	}

	/**
	 * A room's layout color, which its demi border follows. Unlit rooms show only the fixed layout. A lit edge or corner
	 * room keeps its red or orange until its contents have been observed (a demi could still be there); a seen demi, an
	 * empty room or a killed demi makes it a plain lit room.
	 */
	static Color getRoomFill(GauntletRoom room)
	{
		if (room.isHunllefRoom())
			return HUNLLEF_ROOM;
		if (room.isDiscovered() && (!room.canHaveDemiSpawn() || room.getDemiStatus() != GauntletRoom.DemiStatus.UNKNOWN))
			return LIT_ROOM;
		if (room.isGuaranteedDemiSpawn())
			return GUARANTEED_DEMI_ROOM;
		if (room.canHaveDemiSpawn())
			return POSSIBLE_DEMI_ROOM;
		return UNLIT_ROOM;
	}

	/** The living demi seen in a lit room, or null; never anything for an unlit room. */
	static EnemyType getShownDemi(GauntletRoom room)
	{
		if (!room.isDiscovered() || room.getDemiStatus() != GauntletRoom.DemiStatus.ALIVE)
			return null;
		for (GauntletRoom.Enemy enemy : room.getEnemies())
			if (enemy.isDemiBoss() && enemy.isAlive())
				return enemy.getType();
		return null;
	}

	/** The gathered resources with an active node seen in a lit room, in instruction order. */
	static List<Requirement> getShownResources(GauntletRoom room)
	{
		List<Requirement> shown = new ArrayList<>();
		if (!room.isDiscovered())
			return shown;
		for (Requirement resource : Requirement.GATHERED)
			if (room.countResourceNodes(resource) > 0)
				shown.add(resource);
		return shown;
	}
}
