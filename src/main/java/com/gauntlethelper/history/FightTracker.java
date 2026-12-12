/*
 * BSD 2-Clause License
 *
 * Copyright (c) 2026, cdmullen
 * Copyright (c) 2023, rdutta <https://github.com/rdutta>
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
import com.gauntlethelper.game.*;
import com.gauntlethelper.overlay.*;
import com.gauntlethelper.record.*;
import java.awt.Color;
import java.util.*;
import java.util.function.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.coords.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.eventbus.*;

/**
 * Setting Track performance: counts one Hunllef fight, from its first tick to the tick Hunllef or the player dies, and hands
 * it over once. The player's death is held to the end of its tick, as hits can follow it, and a kill until the next tick,
 * since a player who dies with Hunllef has lost. Any other end (leaving, logging out, the setting or plugin turned off) saves
 * a held fight and drops one without a death, and a fight not seen from preparation on is never counted. Reads state only;
 * nothing is shown until the fight is over. Adapted from the boss and stats modules of sudonate91's The Gauntlet, which build
 * on RLCG Performance Tracker. Client thread only.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class FightTracker
{
	private static final int WEAPON_SPEED = 4;
	private static final int SCEPTRE_SPEED = 5;
	/** Ticks that eating puts the next attack back. */
	private static final int FISH_DELAY = 3;
	private static final int COMBO_FOOD_DELAY = 2;
	private static final int NO_DEATH = Integer.MAX_VALUE;

	private final GauntletHelperPlugin plugin;
	private final Client client;
	private final GauntletHelperConfig config;
	private final BiConsumer<GauntletMode, RunStats> finished;
	/** Food clicked and not yet gone, by inventory slot. */
	private final Map<Integer, Integer> eating = new HashMap<>();
	private RunStats run;
	/** The last finished fight, until the next one starts. */
	@Getter
	private RunStats lastRun;
	private GauntletMode mode;
	private boolean wasInPrep;
	private boolean hunllefUsesMagic;
	private int lastAttackTick;
	private int weaponSpeed;
	/** The tick of the first death, the last one counted: the result is held while the run is still here. */
	private int deathTick = NO_DEATH;
	private boolean playerDied;

	/** An attack's style: the Hunllef tile color that means protected from it, and the prayers that boost it. */
	@Getter
	private enum Style
	{
		MAGIC(Color.BLUE, Prayer.AUGURY, Prayer.MYSTIC_VIGOUR, Prayer.MYSTIC_MIGHT, Prayer.MYSTIC_LORE, Prayer.MYSTIC_WILL),
		RANGED(Color.GREEN, Prayer.RIGOUR, Prayer.DEADEYE, Prayer.EAGLE_EYE, Prayer.HAWK_EYE, Prayer.SHARP_EYE),
		MELEE(Color.RED, Prayer.ZEAL, Prayer.PIETY, Prayer.CHIVALRY, Prayer.ULTIMATE_STRENGTH, Prayer.SUPERHUMAN_STRENGTH,
				Prayer.BURST_OF_STRENGTH),
		/** The sceptre, a punch or a kick: melee that no prayer is expected for. */
		NO_WEAPON(Color.RED);

		private final Color protectedColor;
		private final List<Prayer> prayers;

		Style(Color protectedColor, Prayer... prayers)
		{
			this.protectedColor = protectedColor;
			this.prayers = List.of(prayers);
		}

		/** The style of a player's attack animation, null for any other animation. */
		static Style of(int animation)
		{
			switch (animation)
			{
				case AnimationID.HUMAN_CASTWAVE_STAFF:
					return MAGIC;
				case AnimationID.HUMAN_BOW:
					return RANGED;
				case AnimationID.HUMAN_SPEAR_SPIKE:
				case AnimationID.HUMAN_SCYTHE_SWEEP:
					return MELEE;
				case AnimationID.HUMAN_BLUNT_POUND:
				case AnimationID.HUMAN_UNARMEDPUNCH:
				case AnimationID.HUMAN_UNARMEDKICK:
					return NO_WEAPON;
				default:
					return null;
			}
		}
	}

	/** After the plugin's own handler, which reads this tick's phase. */
	@Subscribe(priority = -1)
	public void onGameTick(GameTick event)
	{
		boolean started = wasInPrep && plugin.isInBossFight();
		wasInPrep = plugin.isInPrep();
		// The plugin has left the fight by the game tick of the player's death, which still counts.
		boolean dying = playerDied && client.getTickCount() == deathTick;
		if (!dying && (!plugin.isInBossFight() || !config.trackPerformance() || client.getTickCount() > deathTick))
			end();
		if (started && config.trackPerformance())
			start();
		if (run == null)
			return;
		WorldView view = client.getTopLevelWorldView();
		if (AttemptCapture.isHunllefDeathShown(view))
			countDeathTick();
		if (deathTick == NO_DEATH)
			run.totalTicks++;
		countHazards(view, client.getLocalPlayer().getWorldLocation());
		if (dying)
			end();
	}

	/** After the plugin's own handler: a logout or world hop resets the attempt, a lost connection doesn't. */
	@Subscribe(priority = -1)
	public void onGameStateChanged(GameStateChanged event)
	{
		if (!plugin.isInBossFight())
			end();
		wasInPrep &= plugin.isInPrep();
	}

	/** Before the plugin's own handler, which resets the attempt when the player dies. */
	@Subscribe(priority = 1)
	public void onActorDeath(ActorDeath event)
	{
		boolean player = event.getActor() == client.getLocalPlayer();
		if (run == null || !player && !isHunllef(event.getActor()))
			return;
		countDeathTick();
		playerDied |= player;
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		if (!isCounting())
			return;
		Actor actor = event.getActor();
		if (actor == client.getLocalPlayer())
			countPlayerAttack(actor.getAnimation());
		else if (isHunllef(actor))
			countHunllefAttack(actor.getAnimation());
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (!isCounting())
			return;
		int damage = event.getHitsplat().getAmount();
		if (event.getActor() == client.getLocalPlayer())
			run.damageTaken += damage;
		else if (isHunllef(event.getActor()))
			run.damageDealt += damage;
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (run != null && "Eat".equalsIgnoreCase(event.getMenuOption()))
			eating.put(event.getParam0(), event.getItemId());
	}

	/** A click on food only counts once the food is gone, since the game can ignore the click. */
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (run == null || event.getContainerId() != InventoryID.INV)
			return;
		eating.entrySet().removeIf(food ->
		{
			Item item = event.getItemContainer().getItem(food.getKey());
			if (item != null && item.getId() == food.getValue())
				return false;
			int id = GauntletIds.item(food.getValue());
			if (id == ItemID.GAUNTLET_FOOD)
				lastAttackTick += FISH_DELAY;
			else if (id == ItemID.GAUNTLET_COMBO_FOOD_HM)
				lastAttackTick += COMBO_FOOD_DELAY;
			return true;
		});
	}

	/** A fight is under way, and nobody has died on an earlier tick. */
	private boolean isCounting() { return run != null && client.getTickCount() <= deathTick; }

	/** Counts the tick of the fight's first death here, as the fight can be over by its game tick. */
	private void countDeathTick()
	{
		if (deathTick != NO_DEATH)
			return;
		deathTick = client.getTickCount();
		run.totalTicks++;
	}

	/** The fight is over: a held death or kill is saved, anything else is dropped. */
	void end()
	{
		RunStats ended = run;
		run = null;
		if (deathTick == NO_DEATH)
			return;
		deathTick = NO_DEATH;
		ended.success = !playerDied;
		ended.date = System.currentTimeMillis();
		lastRun = ended;
		finished.accept(mode, ended);
	}

	/** The first attack is as late as any other: a weapon's speed after the fight starts, it starts losing ticks. */
	private void start()
	{
		run = new RunStats();
		run.prepTicks = plugin.getPrepTicks();
		lastRun = null;
		deathTick = NO_DEATH;
		playerDied = false;
		mode = plugin.getMode();
		hunllefUsesMagic = false;
		lastAttackTick = client.getTickCount();
		weaponSpeed = WEAPON_SPEED;
		eating.clear();
	}

	private void countPlayerAttack(int animation)
	{
		Style style = Style.of(animation);
		if (style == null)
			return;
		int tick = client.getTickCount();
		run.playerAttacks++;
		run.lostTicks += Math.max(0, tick - lastAttackTick - weaponSpeed);
		lastAttackTick = tick;
		weaponSpeed = animation == AnimationID.HUMAN_BLUNT_POUND ? SCEPTRE_SPEED : WEAPON_SPEED;
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (style.getProtectedColor().equals(BossTileOverlay.getPrayerColor(npc.getId())))
			{
				run.wrongAttackStyle++;
				run.wrongStyleTicks += weaponSpeed;
			}
		}
		if (!style.getPrayers().isEmpty() && style.getPrayers().stream().noneMatch(this::isActive))
			run.wrongOffensivePrayer++;
	}

	/** Hunllef starts with ranged attacks; an animation of its own shows each change of style. */
	private void countHunllefAttack(int animation)
	{
		switch (animation)
		{
			case AnimationID.HUNLLEF_ATTACK_RANGED:
				run.hunllefAttacks++;
				if (!isActive(hunllefUsesMagic ? Prayer.PROTECT_FROM_MAGIC : Prayer.PROTECT_FROM_MISSILES))
					run.wrongDefensivePrayer++;
				break;
			case AnimationID.HUNLLEF_ATTACK_MELEE:
				run.hunllefStomps++;
				break;
			case AnimationID.HUNLLEF_ATTACK_TRANSITION_MAGIC:
				hunllefUsesMagic = true;
				break;
			case AnimationID.HUNLLEF_ATTACK_TRANSITION_RANGED:
				hunllefUsesMagic = false;
				break;
			default:
				break;
		}
	}

	/** Tornadoes on the player's tile, and a damaging floor tile under the player. */
	private void countHazards(WorldView view, WorldPoint here)
	{
		for (NPC npc : view.npcs())
		{
			if (BossTileOverlay.isTornado(npc.getId()) && here.equals(npc.getWorldLocation()))
				run.tornadoHits++;
		}
		LocalPoint local = LocalPoint.fromWorld(view, here);
		Tile tile = local == null ? null : view.getScene().getTiles()[here.getPlane()][local.getSceneX()][local.getSceneY()];
		GroundObject floor = tile == null ? null : tile.getGroundObject();
		if (floor != null && GauntletIds.object(floor.getId()) == ObjectID.PRIF_GAUNTLET_FLOOR_TILE_01_HIT_HM)
			run.floorTileHits++;
	}

	private boolean isActive(Prayer prayer) { return client.getVarbitValue(prayer.getVarbit()) == 1; }

	private static boolean isHunllef(Actor actor)
	{
		return actor instanceof NPC && BossTileOverlay.getPrayerColor(((NPC) actor).getId()) != null;
	}
}
