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
import com.gauntlethelper.map.*;
import com.gauntlethelper.plan.*;
import java.util.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.coords.*;

/**
 * One run of the task steps' inputs, read-only to the steps. It is built before the first step, once update and the
 * inventory advice have run, and again when the opening ends mid-run and update runs a second time. The player's
 * position is read once, when a step first needs it. Every read goes through guidance; a test subclass overrides the
 * reads it fakes and the forecast.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class TickContext
{
	final Requirements plan;
	final Inventory inv;
	final GroundLoot loot;
	final boolean urgent;
	/** Routes from the player over the loaded tiles; null while the scene isn't loaded (awaitRoute claims then). */
	final LocalPathfinder route;
	final GauntletMap map;
	final OpeningRoute opening;
	final GauntletMode mode;
	/** The guided scene objects, unmodifiable. */
	final Map<TileObject, ObjectKind> objects;
	/** The attempt's demi kills; null when none is set. */
	final DemiBossTracker demiHistory;
	/** The demi sweep, which remembers its direction and destination when selecting. */
	final PerimeterSearch perimeter;
	private final Guidance guidance;
	private boolean located;
	private WorldView view;
	private WorldPoint here;
	private boolean inDemiObjective;
	private boolean retrieveFood;

	/** The context for this run of the task steps, reading through guidance. */
	static TickContext of(Guidance guidance, Requirements plan, Inventory inv, GroundLoot loot, boolean urgent)
	{
		return new TickContext(plan, inv, loot, urgent, guidance.targeting.lastRoute, guidance.gauntletMap, guidance.opening, guidance.getMode(),
			guidance.getObjects(), guidance.demiHistory, guidance.perimeter, guidance);
	}

	/**
	 * A context for the Next pass, and for asking a converted step's helper from outside the step list (HomeSpace's
	 * Next preview). They have no loot or urgency to hand and read neither.
	 */
	static TickContext forPreview(Guidance guidance, Requirements plan, Inventory inv) { return of(guidance, plan, inv, null, false); }

	/** This tick as it will be with these holdings and kills, the player standing where `from` starts; for a forecast, never to publish. */
	TickContext forecast(Requirements after, Inventory afterInv, DemiBossTracker kills, LocalPathfinder from)
	{
		return new TickContext(after, afterInv, loot, urgent, from, map, opening, mode, objects, kills, perimeter, guidance);
	}

	/** A simulation of these holdings, with the food left at home, for a step to add the items a pickup or kill gives. */
	Simulation buildSimulation() { return new Simulation(plan, inv, loot.countHomeFood(), 0); }

	private void locatePlayer()
	{
		if (located)
			return;
		located = true;
		view = readView();
		here = readHere();
		inDemiObjective = readInDemiObjective();
		retrieveFood = plan.isReadyForStoredFood();
	}

	WorldView readView() { return guidance.client.getTopLevelWorldView(); }
	WorldPoint readHere() { return guidance.client.getLocalPlayer().getWorldLocation(); }

	boolean readInDemiObjective()
	{
		GauntletRoom objective = guidance.demiCue.demiRoom.getRoom();
		return objective != null && objective == guidance.getCurrentMapRoom();
	}

	WorldView getView()
	{
		locatePlayer();
		return view;
	}

	WorldPoint getHere()
	{
		locatePlayer();
		return here;
	}

	/** The player is in the active demi room objective's room. */
	boolean isInDemiObjective()
	{
		locatePlayer();
		return inDemiObjective;
	}

	/** The final pickup of the fish left at home is open (Requirements.isReadyForStoredFood). */
	boolean retrieveFood()
	{
		locatePlayer();
		return retrieveFood;
	}

	GauntletRoom getCurrentRoom() { return guidance.getCurrentMapRoom(); }
	boolean isAtHome() { return guidance.isAtHome(); }
	/** The room the opening's work is in; the player's own room once the opening is over. */
	Point getOpeningWorkRoom() { return guidance.orientation.findOpeningWorkRoom(getHere()); }
	boolean isUseful(ObjectKind kind) { return guidance.isUseful(kind, plan); }
	boolean isActive(TileObject object, ObjectKind kind) { return guidance.isActive(object, kind); }
	boolean isLootAllowed(GroundLoot.Entry entry) { return guidance.isLootAllowed(loot, entry); }
	/** The room's neighbors reachable this tick, worked out once a tick for each room. */
	Set<Point> findReachableRoomSteps(Point room) { return guidance.routing.findReachableRoomSteps(room); }
	/** The full-inventory return is latched from an earlier tick. */
	boolean isInventorySpaceReturn() { return guidance.attempt.isInventorySpaceReturn(); }
	/** The live plan's bowl state; asking starts one for a plan seen for the first time. */
	HomeVisit getHomeVisit() { return guidance.getHomeVisit(plan); }
	/** A recipe is craftable now, by the home visit once its crafts were planned. */
	boolean canCraft() { return guidance.canCraft(plan); }
	/** Publishing Decision.walkTo for this room will build a route: a room route to it exists. */
	boolean canWalkTo(Point room) { return guidance.routing.canNavigateTo(room); }
	/** The player's room for the hunt: a doorway tile of an unlit room counts as the lit room it opens from. */
	Point getPlayerMapRoom() { return guidance.mapObserver.getRoomAt(getHere()); }
	/** The demi room objective here still waits for its drops. */
	boolean isAwaitingDemiDrops() { return guidance.demiCue.demiRoom.isAwaitingLoot(guidance.getCurrentMapRoom()); }
	boolean isStaffReturn() { return guidance.attempt.isStaffReturn(); }
	boolean isOuterRoomChecked() { return guidance.attempt.isOuterRoomChecked(); }
	boolean isOutwardTrip() { return guidance.isOutwardTrip(); }

	/** A target, enemy, ground pile or path is already up this tick. */
	boolean hasTask()
	{
		GuidanceState targeting = guidance.targeting;
		return targeting.target != null || targeting.targetKind != null || targeting.enemyTarget != null || targeting.groundTarget != null
			|| !targeting.path.isEmpty();
	}

	/** Living, loaded demis whose drop is still needed. */
	List<NPC> getNeededDemis() { return guidance.getNeededDemis(); }

	/** The player is targeting this NPC or it is targeting the player. */
	boolean isInFightWith(NPC npc)
	{
		Player player = guidance.client.getLocalPlayer();
		return player.getInteracting() == npc || npc.getInteracting() == player;
	}

	/** Walking tiles along route to the nearest loaded door into a neighboring room; MAX_VALUE when unknown. */
	int countDoorSteps(LocalPathfinder route, Point room, Point next) { return guidance.routing.countDoorSteps(route, room, next); }
	boolean isTeleportWorthwhile() { return guidance.isTeleportWorthwhile(); }

	/** Rooms an optimized tour may cross before the return-home reserve of prep time runs out. */
	int getTourBudget()
	{
		if (guidance.planningSeconds < 0)
			return OptimizedTrip.NO_TOUR_LIMIT;
		return OptimizedTrip.computeTourBudget(guidance.planningSeconds, guidance.config.returnWarningSeconds());
	}

	/** The prep timer's seconds left; negative while it hasn't been read. */
	int getSecondsLeft() { return guidance.planningSeconds; }
	/** This room's nodes surely cover what the plan still needs of the resources they give. */
	boolean isRoomSurelyCovering(Point room) { return guidance.harvests.isRoomSurelyCovering(plan, room); }
	/** The nearest active service object in reach as a task; null when none. */
	Decision findServiceTask(ObjectKind service, boolean includeFishingSpots) { return guidance.routing.findServiceTask(service, includeFishingSpots); }
	/** The nearest active station on the player's plane as a task; null when none is in reach. */
	Decision findStationTask(ObjectKind station) { return guidance.routing.findStationTask(station); }
	Player getPlayer() { return guidance.client.getLocalPlayer(); }
	/** Kill guidance is on (the setting; off with no config yet). */
	boolean shouldHighlightEnemies() { return guidance.config != null && guidance.config.highlightTargetedEnemies(); }
	/** Forecast demi shards cover the shortfall, so ordinary kill cues are off (DemiHunt). */
	boolean isOrdinarySuppressed() { return guidance.priorities.hunt.isOrdinarySuppressed(); }
	/** What an ordinary kill is for right now; null when none is needed. */
	String getEnemyReason() { return getEnemyReason(plan, inv); }
	/** What an ordinary kill would be for with this plan and inventory, e.g. once a drop is picked up; null when none. */
	String getEnemyReason(Requirements after, Inventory afterInv) { return guidance.getEnemyReason(after, afterInv); }
	/** The client's game tick. */
	int getTickCount() { return guidance.client.getTickCount(); }
	/** The goals that end a tour of this room, adding new objects to candidates. */
	List<LocalPathfinder.Goal> findRoomExitGoals(Point room, List<TileObject> candidates) { return guidance.routing.findRoomExitGoals(room, candidates); }
	/** The kind of the task published so far this tick, null when there is none. */
	ObjectKind getTaskKind() { return guidance.targeting.targetKind; }

	/** The task published so far this tick is a resource node, with no enemy or ground pile over it. */
	boolean isResourceTask()
	{
		GuidanceState targeting = guidance.targeting;
		return targeting.enemyTarget == null && targeting.groundTarget == null && targeting.target != null && targeting.targetKind != null
			&& targeting.targetKind.resource != null;
	}

	/** The task published so far this tick heads home. */
	boolean isHomeReturn() { return guidance.attempt.isHomeReturn(); }
	/** The object of the task published so far this tick, null when there is none. */
	TileObject getTaskTarget() { return guidance.targeting.target; }
	/** The loaded barriers into Hunllef's room. */
	List<TileObject> getBarriers() { return guidance.barriers; }
	/** The live plan's recipes: its home visit's once they are planned, else its own. */
	List<Requirements.Craft> getCrafts() { return guidance.getCrafts(plan); }
	/** The path of the task published so far this tick; empty when there is none. */
	List<Point> getTaskPath() { return guidance.targeting.path; }
	NPC getTaskEnemy() { return guidance.targeting.enemyTarget; }
	WorldPoint getTaskGround() { return guidance.targeting.groundTarget; }
	/** Next text for another needed pickup after the current one; null when none. */
	String getNextPickupLabel() { return guidance.targeting.nextPickupLabel; }
	/** The demi fight is on, so Next is the move after the kill. */
	boolean isDemiFight() { return guidance.targeting.demiFight; }
	/** Where the move after the kill goes; null with no door to show. */
	Point getAfterKillRoom() { return guidance.targeting.afterKillRoom; }
	/** The move after the kill; null when it is not certain. */
	String getAfterKillLabel() { return guidance.targeting.afterKillLabel; }
	/** The cue for a demi in the move's room as the forecast sees it, kill and drop counted; null when it has none. */
	String getAfterKillObjective() { return guidance.targeting.afterKillObjective; }
	/** The node the move after the kill gathers in the demi's own room; null when it isn't one. */
	TileObject getAfterKillNode() { return guidance.targeting.afterKillNode; }
	/** The demi the plan wants from this room, when it is in the scene. */
	NPC findVisibleDemi(Point room) { return guidance.demiCue.findVisibleDemi(room, plan); }
	/** The door or doorway out of the player's room on the way to this room. */
	TileObject findExitToward(Point room) { return guidance.routing.findExitToward(room); }
	boolean isOpenPassage(TileObject object) { return guidance.isOpenPassage(object); }
	/** A needed node in a lit room on the way to this room. */
	TileObject findNodeOnWay(Point room) { return guidance.routing.findNodeOnWay(room); }
	/** The door to light on the way to this room. */
	TileObject findDoorOnWay(Point room) { return guidance.routing.findDoorOnWay(room); }
	/** The node for this move's text in the room it heads for. */
	TileObject findNodeIn(Point room, String label) { return guidance.routing.findNodeIn(room, label); }
	/** The room tour's first stop. */
	TileObject getTourFirst() { return guidance.tour.roomPlanFirst; }
	/** The room tour's stop after its first; null when it has none. */
	TileObject getTourNext() { return guidance.tour.roomPlanNext; }
	ObjectKind getTourNextKind() { return guidance.targeting.roomPlanNextKind; }
	/** The tour's own goal for its next stop; null when it planned none. */
	LocalPathfinder.Goal getTourNextGoal() { return guidance.tour.roomPlanNextGoal; }

	/** The first stop of this room's tour from a tile, once the task ending there is done; it becomes getTourNext. */
	TileObject previewTourFrom(Point room, Point from) { return guidance.tour.previewFirstStop(plan, guidance.targeting.lastRoute, getView(), room, from); }

	/** As previewTourFrom during the demi hunt, with the tour leaving toward the sweep's next room (null when there is none). */
	TileObject previewHuntTourFrom(Point room, Point from, Point sweepRoom)
	{
		// The tour reads where it leaves the room from the tour goal, which stays the published task's.
		Point published = guidance.targeting.inspectionGoal;
		guidance.targeting.inspectionGoal = sweepRoom;
		TileObject first = previewTourFrom(room, from);
		guidance.targeting.inspectionGoal = published;
		return first;
	}

	/** The node's task text, with how many it gives within the hunt's fish allowance for this plan. */
	String getHuntGatherLabel(TileObject node)
	{
		ObjectKind kind = guidance.objects.get(node);
		int count = guidance.harvests.getGatherCount(kind, node, 0, plan, OpeningBudget.computeHuntFishAllowance(plan, false));
		return count > 0 ? kind.label + " ×" + count : kind.label;
	}

	/** The room setTourGoal aims at. */
	Point getTourGoal() { return guidance.targeting.inspectionGoal; }
	/** The Next text once this room's tour is done. */
	String getAfterRoomLabel() { return guidance.targeting.afterRoomLabel; }
	/** This room's tour ends at a door lighting a new room. */
	boolean isAfterRoomExplore() { return guidance.targeting.afterRoomExplore; }
	/** The first home station on arrival for these crafts; null when none. */
	ObjectKind getHomeArrivalStation(HomeCraftPlan home) { return guidance.objectTask.getHomeArrivalStation(home, plan); }

	/** Goals for this station's active objects, adding them to candidates. */
	List<LocalPathfinder.Goal> findStationGoals(ObjectKind station, List<TileObject> candidates)
	{
		return guidance.routing.findServiceGoals(station, false, null, candidates);
	}

	/** The object's interaction goal. */
	LocalPathfinder.Goal buildServiceGoal(TileObject object, ObjectKind kind, int index) { return guidance.routing.buildServiceGoal(object, kind, index); }
	boolean isTripTeleport() { return guidance.attempt.isTripTeleport(); }
	/** The room the current task leads into; null when there is none. */
	GauntletRoom getDestinationRoom() { return guidance.getDestinationMapRoom(); }
	/** The opening's start encoding; negative before it is known. */
	int getOpeningStartRoom() { return guidance.orientation.openingStartRoom; }
	/** The kind of the Next published so far this tick, null when there is none. */
	ObjectKind getNextKind() { return guidance.targeting.nextKind; }
	/** The spawn room's tool storage; null until it has loaded. */
	TileObject getToolStorage() { return guidance.toolStorage; }
	/** A route home from this room would light a door. */
	boolean hasHomeShortcut(Point room) { return guidance.routing.hasHomeShortcut(room); }
	/** What this room's useful nodes surely still give, by kind; the caller may add to the map. */
	Map<ObjectKind, Integer> countSurelyIn(Point room) { return guidance.harvests.countSurelyIn(plan, room); }
	/** Items gathered so far from the map node at point. */
	int getHarvested(WorldPoint node) { return guidance.harvests.getHarvested(node); }
	/** A home return is latched: full inventory, a home trip, or a staff or trip teleport under way. */
	boolean isReturningHome() { return guidance.isReturningHome(); }

	// Hand-overs that write GuidanceState at decision time: RoomTour reads the tour goal, exits and where the room's
	// tour ends while the steps still run, and gatherCurrentRoom runs RoomTour itself. RoomTour stays a GuidanceState
	// writer, so these are the only writes a step makes.

	/** Tours and exits this tick aim at this room and the map shows it, until a pause clears it. */
	void setTourGoal(Point room) { guidance.targeting.setInspectionGoal(room, false); }

	/** This room's tour ends at a door lighting a new room. */
	void setAfterRoomExplore(boolean explore) { guidance.targeting.afterRoomExplore = explore; }

	/** The neighbors of room whose doors may each end its tour. */
	void setTourExits(Point room, Set<Point> exits)
	{
		guidance.targeting.tourExitRoom = room;
		guidance.targeting.tourExits = exits;
	}

	/** The Next text once this room's tour is done. */
	void setAfterRoomLabel(String label) { guidance.targeting.afterRoomLabel = label; }
	/** This room's tour ends at this home station. */
	void setRoomTerminalService(ObjectKind service) { guidance.targeting.roomTerminalService = service; }

	/** This room's tour becomes the task: the kind of its first stop, null when the room has no needed node. */
	ObjectKind gatherCurrentRoom(WorldPoint at)
	{
		GuidanceState targeting = guidance.targeting;
		return guidance.tour.gatherCurrentRoom(plan, targeting.lastRoute, getView(), at) ? targeting.targetKind : null;
	}
}
