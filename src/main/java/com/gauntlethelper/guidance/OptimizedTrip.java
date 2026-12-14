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
import java.util.function.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.coords.*;
import net.runelite.api.gameval.ItemID;

/**
 * The optimized trip for TaskPriorities: the bounded trip forecast's first
 * move and this room's tour end, the fallback to known needed resources, and the search of the ring or middle layer for
 * gathered resources still short after the demis. Each step decides from the TickContext. Where this room's tour ends and
 * the forecast's summary go up at decision time through the context, because the room tour reads them and they stay when
 * the step doesn't claim.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class OptimizedTrip
{
	/** Travel-time estimate that limits an optimized tour against the remaining prep time. */
	static final int ROUTE_SECONDS_PER_ROOM = 12;
	/** The tour budget while the prep timer hasn't been read. */
	static final int NO_TOUR_LIMIT = 100000;
	/**
	 * A known needed node in a lit edge room beats that search only when it is at least this many rooms closer than the
	 * nearest unopened room it looks for.
	 */
	static final int RING_EDGE_MARGIN_ROOMS = 3;
	/**
	 * Known nodes in lit rooms that surely cover everything still short beat that search when the farthest one needed is
	 * at most this many rooms farther than the unopened room, whose contents are unknown.
	 */
	static final int KNOWN_COVER_EXTRA_ROOMS = 2;
	/**
	 * After the demis, an unopened room to look in at most this many rooms from the player (the room steps of
	 * findSearchPath, the unopened room counted) is searched from where the player is, before the crystal brings them home.
	 */
	static final int NEAR_SEARCH_ROOMS = 2;

	private final TripPlanner tripPlanner = new TripPlanner();
	private final KillObjective kills;

	void reset() { tripPlanner.reset(); }

	/**
	 * After the outer room is checked: plan the trip, decide where this room's tour ends, do this room's work (its
	 * resources, an eligible kill, a useful demi), then take the trip's first move.
	 */
	Decision followOptimizedTrip(TickContext context)
	{
		if (!context.isOuterRoomChecked() || context.opening.isActive() || context.isOutwardTrip() || context.isAtHome() && context.canCraft())
			return null;
		Requirements plan = context.plan;
		Point current = context.opening.getRoomAt(context.getHere());
		GauntletRoom currentRoom = context.map.getRoom(current);
		DemiBossPlan demi = new DemiBossPlan(plan, context.demiHistory);
		Set<Point> reachable = context.findReachableRoomSteps(current);
		TripPlanner.Result forecast = tripPlanner.plan(
			context.map, current, plan, context.inv, context.loot, context.demiHistory, reachable, context.getTourBudget(), true);
		boolean edgeTrip = planRoomTourEnd(context, forecast, current, demi.isUseful(currentRoom));
		Decision work = workThisRoom(context, demi, currentRoom);
		return work != null ? work : takeFirstMove(context, forecast, current, edgeTrip);
	}

	/**
	 * Where this room's tour ends: at a door to light for a resource no known spot covers (afterRoomExplore), toward
	 * the forecast's next room, or at the home station it uses next. True when the forecast's next gather is in an edge
	 * room while resources are looked for in the ring or middle layer.
	 */
	static boolean planRoomTourEnd(TickContext context, TripPlanner.Result forecast, Point current, boolean usefulDemiHere)
	{
		Requirements plan = context.plan;
		// A resource short after the demis with a ring (or, materials only, middle-layer) room unopened: the tour ends at a
		// door toward it, not at a known node in another edge room.
		Map<Integer, Integer> gathers = findRoomGathers(forecast, current);
		Point ring = findRingFrontier(context, current, gathers);
		boolean homeFirst = isHomeWorkFirst(context, forecast, current, gathers);
		boolean edgeTrip = ring != null && !homeFirst && isEdgeGather(context, forecast, current);
		boolean explore = !usefulDemiHere && !homeFirst && plan.needsExploration()
				&& (edgeTrip || TripPlanner.isGatherShortAfterRoom(forecast, plan, context.inv, current)
					|| isNearSearchFirst(context, forecast, current, gathers));
		context.setAfterRoomExplore(explore);
		if (ring != null && explore)
		{
			context.setTourGoal(ring);
			Set<Point> tied = findTiedFirstSteps(context, current, gathers);
			if (tied.size() > 1)
				context.setTourExits(current, tied);
		}
		if (!usefulDemiHere && !explore)
			planTourTerminal(context, forecast, current);
		return edgeTrip;
	}

	/**
	 * The forecast's first step past this room's work: a teleport home (its Next text, once this room surely covers
	 * the rest), another room (the tour heads there), or the bowl, pump or range here (the tour ends at it).
	 */
	private static void planTourTerminal(TickContext context, TripPlanner.Result forecast, Point current)
	{
		for (TripPlanner.Step step : forecast.steps)
		{
			if (step.kind == Simulation.Kind.TELEPORT)
			{
				// Only previewed once this room's nodes surely cover the rest, so Next doesn't flip to a door.
				if (context.isRoomSurelyCovering(current))
					context.setAfterRoomLabel(context.isTeleportWorthwhile() ? step.label : "Return home to finish preparation");
				return;
			}
			if (!step.room.equals(current))
			{
				context.setTourGoal(step.room);
				return;
			}
			if (step.kind == Simulation.Kind.CRAFT)
			{
				context.setRoomTerminalService(ObjectKind.BOWL);
				return;
			}
			if (step.kind == Simulation.Kind.FILL)
			{
				context.setRoomTerminalService(ObjectKind.WATER);
				return;
			}
			if (step.kind == Simulation.Kind.COOK)
			{
				if (!context.canCraft())
					context.setRoomTerminalService(ObjectKind.RANGE);
				return;
			}
		}
	}

	/** A demi here whose drop is needed, else this room's needed resources, else an eligible kill. */
	private Decision workThisRoom(TickContext context, DemiBossPlan demi, GauntletRoom currentRoom)
	{
		// The room's nodes wait until its targeted demi is dead.
		if (demi.isUseful(currentRoom))
			return Decision.CLAIM_ONLY.withGuidancePaused().withInstruction(demi.getObjective(currentRoom));
		ObjectKind kind = context.gatherCurrentRoom(context.getHere());
		if (kind != null)
			return Decision.CLAIM_ONLY.withInstruction(kind.label);
		return kills.fightOrdinaryEnemy(context);
	}

	/**
	 * The forecast's first move: a teleport or walk home, the walk to another room, or the step here (search, craft,
	 * fill, cook, gather). Null when there is none, or when it is a home trip that would leave a gathered resource
	 * short (lighting a room comes first; time-low guidance still sends the player home first).
	 */
	static Decision takeFirstMove(TickContext context, TripPlanner.Result forecast, Point current, boolean edgeTrip)
	{
		TripPlanner.Step first = forecast.getNextTask();
		if (first == null)
			return null;
		// No known spot in reach for a missing fish, grym leaf or other gathered resource: fall through to lighting a
		// room (steered home by inspectionGoal) instead of a home trip that leaves it short.
		if (isSearchBeforeMove(context, forecast, first, current, edgeTrip))
			return null;
		if (first.kind == Simulation.Kind.TELEPORT)
			return teleportOrWalkHome(context, first);
		if (!first.room.equals(current))
			return walkOrNull(context, first.room, first.label);
		return takeStepHere(context, first, current);
	}

	/** Looking for a room to light comes before the forecast's first move, to another room. */
	private static boolean isSearchBeforeMove(TickContext context, TripPlanner.Result forecast, TripPlanner.Step first, Point current, boolean edgeTrip)
	{
		Map<Integer, Integer> gathers = findRoomGathers(forecast, current);
		return !first.room.equals(current) && (edgeTrip || TripPlanner.isGatherShortHomeTrip(forecast, context.plan, context.inv)
				|| isNearSearchFirst(context, forecast, current, gathers))
				&& !isHomeWorkFirst(context, forecast, current, gathers);
	}

	/** takeFirstMove will pass the forecast's first move over, for a forecast context after a demi kill. */
	static boolean isFirstMovePassedOver(TickContext after, TripPlanner.Result forecast, Point current)
	{
		TripPlanner.Step first = forecast.getNextTask();
		Map<Integer, Integer> gathers = findRoomGathers(forecast, current);
		boolean edgeTrip = isEdgeGather(after, forecast, current) && findRingFrontier(after, current, gathers) != null
				&& !isHomeWorkFirst(after, forecast, current, gathers);
		return first != null && isSearchBeforeMove(after, forecast, first, current, edgeTrip);
	}

	private static Decision teleportOrWalkHome(TickContext context, TripPlanner.Step first)
	{
		if (context.isTeleportWorthwhile())
			return Decision.CLAIM_ONLY.withGuidancePaused().withTripTeleport().withInstruction(first.label);
		return context.canWalkTo(GauntletMap.HOME) ? Decision.walkTo(GauntletMap.HOME, "Return home to finish preparation") : null;
	}

	/** The walk to room under instruction, touring lit rooms on the way; null with no room route. */
	private static Decision walkOrNull(TickContext context, Point room, String instruction)
	{
		return context.canWalkTo(room) ? Decision.walkTo(room, instruction).withGatherPrefix("") : null;
	}

	/** A first move in this room: its station or node is the task, else its text alone. */
	private static Decision takeStepHere(TickContext context, TripPlanner.Step first, Point current)
	{
		if (first.kind == Simulation.Kind.CRAFT)
			return craftHere(context, first, current);
		if (first.kind == Simulation.Kind.FILL)
			return useServiceOrNull(context.findServiceTask(ObjectKind.WATER, !context.isAtHome()), first.label);
		if (first.kind == Simulation.Kind.COOK && !context.canCraft())
			return useServiceOrNull(context.findServiceTask(ObjectKind.RANGE, false), first.label);
		if (first.kind == Simulation.Kind.GATHER)
			return context.gatherCurrentRoom(context.getHere()) != null ? Decision.CLAIM_ONLY : null;
		return Decision.CLAIM_ONLY.withGuidancePaused().withInstruction(first.label);
	}

	/** The bowl on this plane is the task; with none in reach the step still claims and its text says it waits. */
	private static Decision craftHere(TickContext context, TripPlanner.Step first, Point current)
	{
		context.setTourGoal(current);
		Decision bowl = context.findStationTask(ObjectKind.BOWL);
		return bowl != null ? bowl.withInstruction(first.label)
			: Decision.CLAIM_ONLY.withInstruction(first.label + Routing.describeWaiting(ObjectKind.BOWL));
	}

	private static Decision useServiceOrNull(Decision service, String instruction) { return service == null ? null : service.withInstruction(instruction); }

	/** Rooms an optimized tour may cross before the return-home reserve of prep time runs out. */
	static int computeTourBudget(int planningSeconds, int returnWarningSeconds)
	{
		return Math.max(0, (planningSeconds - Math.max(0, returnWarningSeconds)) / ROUTE_SECONDS_PER_ROOM);
	}

	/**
	 * A known missing resource is preferable to opening unrelated rooms: this room's, else the nearest room with a
	 * useful node (outside the edge while the ring or middle layer is searched), else the next room toward it.
	 */
	Decision gatherKnownResources(TickContext context)
	{
		ObjectKind published = context.getTaskKind();
		if (context.opening.isActive() || context.isOutwardTrip() || published != ObjectKind.DOOR && published != null)
			return null;
		WorldPoint here = context.getHere();
		ObjectKind kind = context.gatherCurrentRoom(here);
		if (kind != null)
			return Decision.CLAIM_ONLY.withInstruction(kind.label);
		Point current = context.opening.getRoomAt(here);
		Point ring = findRingFrontier(context, current, Collections.emptyMap());
		Point chosen = findNearestNodeRoom(context, current, ring != null);
		if (chosen != null && context.canWalkTo(chosen))
			return Decision.walkTo(chosen, "Return to known needed resources").withGatherPrefix("");
		return ring == null ? null : walkOrNull(context, ring, "Light room");
	}

	/** The nearest other room, by the room path, with a known useful node; edge rooms are left out while skipEdge. Null when none. */
	private static Point findNearestNodeRoom(TickContext context, Point current, boolean skipEdge)
	{
		List<Point> route = findNearestNodeRoute(context, current, room -> !room.equals(current) && !(skipEdge && context.map.getRoom(room).isPerimeter()));
		return route.isEmpty() ? null : route.get(route.size() - 1);
	}

	/** The room path from at to the nearest room with a known useful node that rooms accepts, the first found on a tie; empty when none. */
	private static List<Point> findNearestNodeRoute(TickContext context, Point at, Predicate<Point> rooms)
	{
		List<Point> nearest = Collections.emptyList();
		for (Map.Entry<Point, ObjectKind> e : context.map.findActiveNodes().entrySet())
		{
			if (!context.isUseful(e.getValue()))
				continue;
			Point room = context.opening.getRoomAt(e.getKey().getX(), e.getKey().getY());
			if (!rooms.test(room))
				continue;
			List<Point> route = context.map.findPath(at, room);
			if (!route.isEmpty() && (nearest.isEmpty() || route.size() < nearest.size()))
				nearest = route;
		}
		return nearest;
	}

	/**
	 * The first room to light (or walk into) toward the nearest unopened room where short resources are searched: the ring
	 * around Hunllef's room (GauntletMap.findRingPath) or the ring and middle layer (GauntletMap.findInteriorPath), as
	 * findSearchPath chooses. gathered counts the items this room's planned gathers will add. Null
	 * in any other state, once no such room can be reached without lighting an edge room, or when known nodes win
	 * (isKnownFirst).
	 */
	private static Point findRingFrontier(TickContext context, Point current, Map<Integer, Integer> gathered)
	{
		if (!isGatherShortAfterDemis(context.plan, gathered))
			return null;
		Predicate<Point> firstStep = context.findReachableRoomSteps(current)::contains;
		ToIntFunction<Point> firstTiles = neighbor -> context.countDoorSteps(context.route, current, neighbor);
		List<Point> path = findSearchPath(context, gathered, current, firstStep, firstTiles);
		if (path.size() < 2)
			return null;
		// This room counts for what its nodes surely still give: the forecast's gathers credit a half-used node in full.
		Map<Integer, Integer> here = countSurelyHere(context, current);
		boolean knownFirst = isKnownFirst(context, current, here, Set.of(current), path.size() - 1, context.getTourBudget());
		return knownFirst ? null : context.map.findFrontier(path);
	}

	/**
	 * Known nodes beat a search whose unopened room is searchRooms rooms from at: a needed one in another lit edge room
	 * is at least RING_EDGE_MARGIN_ROOMS rooms closer, or the known nodes surely cover everything still short and the
	 * farthest one needed is at most KNOWN_COVER_EXTRA_ROOMS rooms farther and within budget, the rooms the time left allows.
	 * Rooms in worked are left out: gathered counts them.
	 */
	private static boolean isKnownFirst(TickContext context, Point at, Map<Integer, Integer> gathered, Set<Point> worked, int searchRooms, int budget)
	{
		return findNearestEdgeNodeRooms(context, at, worked) + RING_EDGE_MARGIN_ROOMS <= searchRooms
				|| countRoomsToCover(context, at, gathered, worked, budget) <= searchRooms + KNOWN_COVER_EXTRA_ROOMS;
	}

	/**
	 * Rooms from at to the farthest lit room needed, nearest first, to surely cover what is short past gathered;
	 * MAX_VALUE / 2 when they don't, when that room and the way home from it (none with a crystal held) are over budget, or
	 * when the nearest is an inner room, which is worked before an edge room either way.
	 */
	private static int countRoomsToCover(TickContext context, Point at, Map<Integer, Integer> gathered, Set<Point> worked, int budget)
	{
		Map<Integer, Integer> total = new HashMap<>(gathered);
		List<KnownRoom> known = listKnownRooms(context, at, gathered, worked);
		if (known.isEmpty() || !known.get(0).edge)
			return Integer.MAX_VALUE / 2;
		for (KnownRoom room : known)
		{
			room.sure.forEach((item, quantity) -> total.merge(item, quantity, Integer::sum));
			if (isGatherShortAfterDemis(context.plan, total))
				continue;
			boolean crystal = context.inv.getHeld(ItemID.GAUNTLET_TELEPORT_CRYSTAL_HM) > 0;
			int back = crystal ? 0 : context.map.findPath(room.point, GauntletMap.HOME).size() - 1;
			return room.rooms + back <= budget ? room.rooms : Integer.MAX_VALUE / 2;
		}
		return Integer.MAX_VALUE / 2;
	}

	/**
	 * Whether everything still short is surely gathered without lighting a room: follows the route's own choices from
	 * current, the nearest known room each time, until nothing is short or a search for an unopened room would win.
	 */
	static boolean isCoveredWithoutLighting(TickContext context, Point current)
	{
		Map<Integer, Integer> gathered = countSurelyHere(context, current);
		Set<Point> worked = new HashSet<>(Set.of(current));
		Point at = current;
		int budget = context.getTourBudget();
		while (isGatherShortAfterDemis(context.plan, gathered))
		{
			Predicate<Point> firstStep = at.equals(current) ? context.findReachableRoomSteps(current)::contains : room -> true;
			int searchRooms = findSearchPath(context, gathered, at, firstStep, room -> 0).size() - 1;
			List<KnownRoom> known = listKnownRooms(context, at, gathered, worked);
			if (known.isEmpty() || searchRooms > 0 && known.get(0).edge
					&& !isKnownFirst(context, at, gathered, worked, searchRooms, budget))
				return false;
			KnownRoom next = known.get(0);
			next.sure.forEach((item, quantity) -> gathered.merge(item, quantity, Integer::sum));
			worked.add(next.point);
			at = next.point;
			budget -= next.rooms;
		}
		return true;
	}

	/** A lit room with nodes of something still short: the rooms to it and what they surely give (item id to quantity). */
	@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
	private static final class KnownRoom
	{
		final Point point;
		final int rooms;
		final boolean edge;
		final Map<Integer, Integer> sure;
	}

	/** The lit rooms outside worked, nearest first (an inner room before an edge room), that surely give something short past gathered. */
	private static List<KnownRoom> listKnownRooms(TickContext context, Point at, Map<Integer, Integer> gathered, Set<Point> worked)
	{
		List<KnownRoom> known = new ArrayList<>();
		for (GauntletRoom room : context.map.getRooms())
		{
			Point point = context.map.getRelative(room);
			if (worked.contains(point))
				continue;
			Map<Integer, Integer> sure = countSurelyIn(context, room, gathered);
			List<Point> route = sure.isEmpty() ? Collections.emptyList() : context.map.findPath(at, point);
			if (!route.isEmpty())
				known.add(new KnownRoom(point, route.size() - 1, room.isPerimeter(), sure));
		}
		known.sort(Comparator.comparingInt((KnownRoom room) -> room.rooms).thenComparing(room -> room.edge));
		return known;
	}

	/**
	 * What another room's active nodes surely still give of each resource short past gathered: each node one under its
	 * nominal yield, less what it already gave, because a spot can run out early.
	 */
	private static Map<Integer, Integer> countSurelyIn(TickContext context, GauntletRoom room, Map<Integer, Integer> gathered)
	{
		Map<Integer, Integer> sure = new HashMap<>();
		for (GauntletRoom.ResourceNode node : room.getResources())
		{
			Requirement resource = node.getKind().resource;
			if (!node.isActive() || resource == null || !isShort(context.plan, gathered, resource))
				continue;
			int nominal = node.getKind().getNominalYield();
			int quantity = nominal <= 1 ? nominal : nominal - context.getHarvested(node.getLocation()) - 1;
			if (quantity > 0)
				sure.merge(resource.getItemId(), quantity, Integer::sum);
		}
		return sure;
	}

	private static Map<Integer, Integer> countSurelyHere(TickContext context, Point current)
	{
		Map<Integer, Integer> sure = new HashMap<>();
		context.countSurelyIn(current).forEach((kind, quantity) -> sure.merge(kind.resource.getItemId(), quantity, Integer::sum));
		return sure;
	}

	/**
	 * The search path for gathered resources still short. The Corrupted Gauntlet: the ring with fish short (it holds
	 * the guaranteed fish room), else the ring or middle layer alike. The regular Gauntlet, whose ring has no fish
	 * room: the ring while a short material's guaranteed ring room hasn't been seen (it is surely in an undiscovered
	 * ring room), else, fish included, the ring or middle layer alike.
	 */
	private static List<Point> findSearchPath(TickContext context, Map<Integer, Integer> gathered, Point current, Predicate<Point> firstStep,
			ToIntFunction<Point> firstTiles)
	{
		return chooseSearch(context, gathered, current, firstStep).find(current, firstStep, firstTiles);
	}

	private static RoomSearch chooseSearch(TickContext context, Map<Integer, Integer> gathered, Point current, Predicate<Point> firstStep)
	{
		if (context.mode != GauntletMode.REGULAR)
			return isFishShort(context.plan, gathered) ? context.map::findRingPath : context.map::findInteriorPath;
		boolean ring = isGuaranteedMaterialShort(context.plan, gathered, context.map) && context.map.findRingPath(current, firstStep, room -> 0).size() >= 2;
		return ring ? context.map::findRingPath : context.map::findInteriorPath;
	}

	/** One of GauntletMap's searches for an unopened room. */
	private interface RoomSearch
	{
		List<Point> find(Point from, Predicate<Point> firstStep, ToIntFunction<Point> firstTiles);
	}

	/**
	 * The rooms next to current that start a search path as cheap as any, leaving the walk to their doors out: which of
	 * them is nearest changes as the player crosses the room, so the walk can't settle where this room's tour ends.
	 */
	private static Set<Point> findTiedFirstSteps(TickContext context, Point current, Map<Integer, Integer> gathered)
	{
		Set<Point> reachable = context.findReachableRoomSteps(current);
		RoomSearch search = chooseSearch(context, gathered, current, reachable::contains);
		Set<Point> tied = new HashSet<>();
		int best = Integer.MAX_VALUE;
		for (Point step : reachable)
		{
			List<Point> path = search.find(current, step::equals, room -> 0);
			if (path.size() < 2)
				continue;
			int cost = context.map.countInnerPathCost(path);
			if (cost < best)
			{
				best = cost;
				tied.clear();
			}
			if (cost == best)
				tied.add(step);
		}
		return tied;
	}

	/**
	 * Regular Gauntlet: ore, bark or linum tirinum is still short once gathered is added, and no ring room has been seen
	 * with enough of it to be its guaranteed room (GauntletMap.hasRingGuaranteeRoom).
	 */
	static boolean isGuaranteedMaterialShort(Requirements plan, Map<Integer, Integer> gathered, GauntletMap map)
	{
		for (Requirement resource : Requirement.MATERIALS)
			if (isShort(plan, gathered, resource) && !map.hasRingGuaranteeRoom(resource))
				return true;
		return false;
	}

	/** Rooms from at to the nearest known useful node in an edge room outside worked, through open rooms; MAX_VALUE / 2 when none. */
	private static int findNearestEdgeNodeRooms(TickContext context, Point at, Set<Point> worked)
	{
		List<Point> route = findNearestNodeRoute(context, at, room -> !worked.contains(room) && context.map.getRoom(room).isPerimeter());
		return route.isEmpty() ? Integer.MAX_VALUE / 2 : route.size() - 1;
	}

	/** Resources are being looked for in the ring or middle layer (findRingFrontier): other edge rooms' nodes are not Next. */
	static boolean shouldSearchRing(TickContext context)
	{
		return context.opening.isInitialized() && !context.opening.isActive() && context.isOuterRoomChecked()
				&& findRingFrontier(context, context.opening.getRoomAt(context.getHere()), Collections.emptyMap()) != null;
	}

	/**
	 * The upgrades are held and a gathered resource (ore, bark, linum tirinum, Grym leaves, fish) is still short once
	 * gathered (item id to quantity) is added.
	 */
	static boolean isGatherShortAfterDemis(Requirements plan, Map<Integer, Integer> gathered)
	{
		return plan.getRow(Requirement.UPGRADES).isComplete() && countGatherShort(plan, gathered) > 0;
	}

	/**
	 * After the demis, with one gathered resource still short and the forecast's trip home a worthwhile teleport:
	 * teleport home, do the home work there, then walk out for the resource, only when the nearest unopened room to look
	 * in is more than NEAR_SEARCH_ROOMS rooms from here and more than twice as many rooms from here as from home.
	 * Otherwise the walk out from here wins, and the crystal brings the player home from there; equal costs walk. With
	 * two or more short the search may run on well past that room, where the crystal is worth more. It waits until this
	 * room's contents have been seen: on the door tile of a room just lit its nodes aren't loaded yet.
	 * gathered counts this room's planned gathers.
	 */
	static boolean isHomeWorkFirst(TickContext context, TripPlanner.Result forecast, Point current, Map<Integer, Integer> gathered)
	{
		if (countGatherShort(context.plan, gathered) != 1 || !isTeleportFromSeenRoom(context, forecast, current, gathered))
			return false;
		List<Point> fromHere = findSearchPath(context, gathered, current, context.findReachableRoomSteps(current)::contains, room -> 0);
		List<Point> fromHome = findSearchPath(context, gathered, GauntletMap.HOME, room -> true, room -> 0);
		return fromHere.size() >= 2 && fromHome.size() >= 2 && isHomeWorkFirst(fromHere.size() - 1, fromHome.size() - 1);
	}

	/**
	 * Rooms to the search's unopened room from here and from home: going home first walks there and back from home, the
	 * walk from here goes once and teleports home after. A room within NEAR_SEARCH_ROOMS of here is always searched from
	 * here, so players don't take the trip home for the end of prep.
	 */
	static boolean isHomeWorkFirst(int roomsFromHere, int roomsFromHome) { return roomsFromHere > NEAR_SEARCH_ROOMS && roomsFromHere > 2 * roomsFromHome; }

	/**
	 * After the demis, with a material (ore, bark, linum tirinum) or Grym leaves still short past this room's gathers, its
	 * tool held and a slot for it, but the forecast's next move a worthwhile teleport home because the fish still short
	 * don't all fit (TripPlanner.isGatherShortHomeTrip then keeps the home trip): light the nearest unopened room to look
	 * in from here when it is within NEAR_SEARCH_ROOMS rooms, and the crystal brings the player home after. Fish wait
	 * for their own trip as before. gathered counts this room's planned gathers.
	 */
	static boolean isNearSearchFirst(TickContext context, TripPlanner.Result forecast, Point current, Map<Integer, Integer> gathered)
	{
		if (!hasRoomForShortGathers(context, gathered) || !isTeleportFromSeenRoom(context, forecast, current, gathered))
			return false;
		List<Point> fromHere = findSearchPath(context, gathered, current, context.findReachableRoomSteps(current)::contains, room -> 0);
		return fromHere.size() >= 2 && fromHere.size() - 1 <= NEAR_SEARCH_ROOMS;
	}

	/**
	 * After the demis with a gathered resource still short past gathered, this room's contents seen (on the door tile of
	 * a room just lit its nodes aren't loaded yet), and the forecast's first step past this room a worthwhile teleport home.
	 */
	private static boolean isTeleportFromSeenRoom(TickContext context, TripPlanner.Result forecast, Point current, Map<Integer, Integer> gathered)
	{
		GauntletRoom here = context.map.getRoom(current);
		return here != null && here.hasObservedContents() && isGatherShortAfterDemis(context.plan, gathered) && isTeleportAfterRoom(forecast, current)
				&& context.isTeleportWorthwhile();
	}

	/**
	 * A material or Grym leaves is short past gathered, every short one's tool is held, and the free slots left after
	 * gathered hold them all (a stack takes one slot, none when some are held).
	 */
	private static boolean hasRoomForShortGathers(TickContext context, Map<Integer, Integer> gathered)
	{
		int free = context.inv.getFreeSlots();
		for (Map.Entry<Integer, Integer> entry : gathered.entrySet())
			free -= Simulation.isStacked(entry.getKey()) ? context.inv.getHeld(entry.getKey()) > 0 ? 0 : 1 : entry.getValue();
		int slots = 0;
		boolean any = false;
		for (Requirement resource : Requirement.GATHERED)
		{
			int id = resource.getItemId();
			int resourceShort = context.plan.getRow(resource).getMissing() - gathered.getOrDefault(id, 0);
			if (resource == Requirement.FISH || resourceShort <= 0)
				continue;
			if (resource.getTool() > 0 && context.inv.getHeld(resource.getTool()) == 0)
				return false;
			any = true;
			if (!Simulation.isStacked(id))
				slots += resourceShort;
			else if (context.inv.getHeld(id) == 0 && !gathered.containsKey(id))
				slots++;
		}
		return any && free >= slots;
	}

	/**
	 * The teleport home's Next while anything gathered is still short after the demis, e.g. "After home: mine 3 ore,
	 * catch 4 paddlefish": coming home after the hunt usually means prep is done, so everything still to get outside
	 * home is listed, in Requirement.GATHERED order. Fish stored at home already count toward FISH's row. Null when
	 * nothing is short.
	 */
	static String describeGatherAfterHome(Requirements plan)
	{
		if (!plan.getRow(Requirement.UPGRADES).isComplete())
			return null;
		StringBuilder list = new StringBuilder();
		for (Requirement resource : Requirement.GATHERED)
		{
			int missing = plan.getRow(resource).getMissing();
			if (missing <= 0)
				continue;
			list.append(list.length() == 0 ? "After home: " : ", ").append(describeGather(resource, missing));
		}
		return list.length() == 0 ? null : list.toString();
	}

	/** "mine 3 ore", from the resource's gather label ("Mine ore"); one Grym leaf is "pick 1 grym leaf". */
	private static String describeGather(Requirement resource, int count)
	{
		String label = resource.getGatherLabel().toLowerCase(Locale.ROOT);
		int space = label.indexOf(' ');
		String noun = label.substring(space + 1);
		if (resource == Requirement.GRYM_LEAVES && count == 1)
			noun = "grym leaf";
		return label.substring(0, space) + " " + count + " " + noun;
	}

	/** How many gathered resources are still short once gathered (item id to quantity) is added. */
	private static int countGatherShort(Requirements plan, Map<Integer, Integer> gathered)
	{
		int count = 0;
		for (Requirement resource : Requirement.GATHERED)
			if (isShort(plan, gathered, resource))
				count++;
		return count;
	}

	/** The resource is still short once gathered (item id to quantity) is added. */
	private static boolean isShort(Requirements plan, Map<Integer, Integer> gathered, Requirement resource)
	{
		return plan.getRow(resource).getMissing() > gathered.getOrDefault(resource.getItemId(), 0);
	}

	/** The forecast's first step past this room's gathers and inventory work is the teleport home. */
	private static boolean isTeleportAfterRoom(TripPlanner.Result forecast, Point current)
	{
		for (TripPlanner.Step step : forecast.steps)
		{
			if (step.room.equals(current) && (step.kind == Simulation.Kind.GATHER || step.kind.isInventoryOnly()))
				continue;
			return step.kind == Simulation.Kind.TELEPORT;
		}
		return false;
	}

	/** Fish is still short once gathered (item id to quantity) is added. */
	static boolean isFishShort(Requirements plan, Map<Integer, Integer> gathered) { return isShort(plan, gathered, Requirement.FISH); }

	/** What the forecast's leading steps in room gather, by item id. */
	private static Map<Integer, Integer> findRoomGathers(TripPlanner.Result forecast, Point room)
	{
		Map<Integer, Integer> gathered = new HashMap<>();
		for (TripPlanner.Step step : forecast.steps)
		{
			if (!step.room.equals(room))
				break;
			if (step.kind == Simulation.Kind.GATHER)
				gathered.merge(step.itemId, step.quantity, Integer::sum);
		}
		return gathered;
	}

	/** The forecast's first step outside current gathers in an edge or corner room. */
	private static boolean isEdgeGather(TickContext context, TripPlanner.Result forecast, Point current)
	{
		for (TripPlanner.Step step : forecast.steps)
			if (!step.room.equals(current))
				return step.kind == Simulation.Kind.GATHER && context.map.getRoom(step.room).isPerimeter();
		return false;
	}
}
