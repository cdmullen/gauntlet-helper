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
import com.gauntlethelper.plan.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.inject.*;
import net.runelite.api.*;
import net.runelite.api.Point;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.*;
import net.runelite.client.ui.overlay.*;

/**
 * Read-only teal/gray states over the singing bowl recipe buttons; a wanted recipe that isn't crafted this visit is
 * left plain.
 */
public class CraftOverlay extends Overlay
{
	/** Never crafted this attempt, or already made: dimmed like a disabled button. */
	static final Color DONE_FILL = new Color(40, 40, 40, 190);

	private final Client client;
	private final GauntletHelperPlugin plugin;
	private final GauntletHelperConfig config;

	@Inject
	CraftOverlay(Client client, GauntletHelperPlugin plugin, GauntletHelperConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(PRIORITY_HIGH);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!plugin.arePrepCuesAllowed())
			return null;
		Widget root = client.getWidget(InterfaceID.Skillmulti.UNIVERSE);
		if (root == null || root.isHidden())
			return null;
		List<Map.Entry<Widget, Widget>> buttons = findRecipeButtons();
		learnKeys(buttons);
		Requirements plan = plugin.getPlan();
		if (!config.highlightSingingBowlCrafting() || plan == null)
			return null;
		// At home every craft the visit has room for is marked at once (basic staff, attuned staff, armor, the held
		// upgrades' weapon lines, then vials), so a quick run of bowl clicks needs no guess. Away
		// from home the plan's own list marks only its first recipe.
		HomeVisit visit = plugin.getHomeVisit();
		HomeCraftPlan home = visit.getHomeCraftPlan();
		Map<Integer, Integer> counts = new LinkedHashMap<>();
		if (home != null)
			for (Requirements.Craft craft : home.getCrafts())
				counts.merge(craft.itemId, 1, Integer::sum);
		else if (!visit.getCrafts().isEmpty())
			counts.put(visit.getCrafts().get(0).itemId, 1);
		// Right after a craft the menu already shows the new inventory while the plan waits for the next tick: leave
		// out what was just made, so a finished piece isn't offered again.
		Map<Integer, Integer> live = readHeld(client.getItemContainer(InventoryID.INV));
		if (live != null && plan.getInventory() != null && !live.equals(plan.getInventory().getHeldItems()))
			counts.replaceAll((item, count) -> count - Math.max(0, countMade(live, plan.getInventory().getHeldItems(), item)));
		// Teal: craft now. Plain: wanted, not now. Gray: never made or finished.
		Color color = config.currentActionColor();
		for (Map.Entry<Widget, Widget> button : buttons)
		{
			Widget icon = button.getValue();
			Rectangle bounds = button.getKey().getBounds();
			// Armor upgrades share the basic piece's recipe slots: the slot stands for that piece's next goal step.
			int itemId = plan.getArmorRecipe(getRecipe(icon.getItemId()));
			int count = counts.getOrDefault(itemId, 0);
			if (count <= 0)
			{
				// A wanted recipe that isn't crafted this visit stays plain; a craft just made (marked, now used up)
				// grays out at once.
				if (!counts.containsKey(itemId) && plan.needsCraft(itemId))
					continue;
				graphics.setColor(DONE_FILL);
				graphics.fill(bounds);
				continue;
			}
			OverlayStrokes.fillAndOutline(graphics, bounds, color, 45, OverlayStrokes.MEDIUM);
			// How many times to click the recipe in this visit, under its icon.
			Rectangle iconBounds = icon.getBounds();
			if (home != null && iconBounds != null && !iconBounds.isEmpty())
			{
				String text = Integer.toString(countClicks(counts, itemId));
				FontMetrics metrics = graphics.getFontMetrics();
				OverlayUtil.renderTextLocation(graphics, new Point(iconBounds.x
						+ (iconBounds.width - metrics.stringWidth(text)) / 2,
						iconBounds.y + iconBounds.height + metrics.getAscent()), text, color);
			}
		}
		return null;
	}

	/**
	 * The recipe a bowl button's icon stands for, as the plan names it (GauntletIds). The regular Gauntlet's bowl shows
	 * the regular empty vial, which GauntletIds leaves alone; the plan crafts it as the Corrupted one.
	 */
	static int getRecipe(int iconItemId)
	{
		int itemId = GauntletIds.item(iconItemId);
		return itemId == ItemID.GAUNTLET_VIAL_EMPTY ? ItemID.GAUNTLET_VIAL_EMPTY_HM : itemId;
	}

	/** How many more of a recipe the live inventory holds than the plan's; an empty vial of either Gauntlet counts. */
	static int countMade(Map<Integer, Integer> live, Map<Integer, Integer> planned, int itemId)
	{
		int made = live.getOrDefault(itemId, 0) - planned.getOrDefault(itemId, 0);
		if (itemId == ItemID.GAUNTLET_VIAL_EMPTY_HM)
			made += live.getOrDefault(ItemID.GAUNTLET_VIAL_EMPTY, 0) - planned.getOrDefault(ItemID.GAUNTLET_VIAL_EMPTY, 0);
		return made;
	}

	/** The open menu's visible recipe buttons with bounds and an item icon, in widget order: each button and its icon. */
	private List<Map.Entry<Widget, Widget>> findRecipeButtons()
	{
		List<Map.Entry<Widget, Widget>> buttons = new ArrayList<>();
		for (int id = InterfaceID.Skillmulti.A; id <= InterfaceID.Skillmulti.R; id++)
		{
			Widget slot = client.getWidget(id);
			if (slot == null || slot.isHidden() || slot.getBounds() == null || slot.getBounds().isEmpty())
				continue;
			Widget icon = findItem(slot, Collections.newSetFromMap(new IdentityHashMap<>()));
			if (icon != null)
				buttons.add(new AbstractMap.SimpleImmutableEntry<>(slot, icon));
		}
		return buttons;
	}

	/** Learns each recipe button's key from its position in the open menu, for the bowl key line (BowlKeys). */
	private void learnKeys(List<Map.Entry<Widget, Widget>> buttons)
	{
		List<Map.Entry<Widget, Widget>> ordered = new ArrayList<>(buttons);
		// Number keys follow the buttons' reading order on screen.
		ordered.sort(Comparator.comparingInt((Map.Entry<Widget, Widget> button) -> button.getKey().getBounds().y)
				.thenComparingInt(button -> button.getKey().getBounds().x));
		List<Integer> items = new ArrayList<>();
		for (Map.Entry<Widget, Widget> button : ordered)
			items.add(getRecipe(button.getValue().getItemId()));
		plugin.getBowlKeys().learn(items);
	}

	/**
	 * Clicks on a recipe button this visit: its marked crafts, and for an armor or weapon button every tier of that
	 * piece or weapon the visit makes, since the bowl upgrades it one tier per click on the same button.
	 */
	static int countClicks(Map<Integer, Integer> counts, int itemId)
	{
		int family = BowlKeys.getFamily(itemId);
		if (family < 0)
			return counts.getOrDefault(itemId, 0);
		int clicks = 0;
		for (Map.Entry<Integer, Integer> craft : counts.entrySet())
			if (BowlKeys.getFamily(craft.getKey()) == family)
				clicks += Math.max(0, craft.getValue());
		return clicks;
	}

	/** Held items by id (as the plan reads them, GauntletIds) from the live inventory, or null when it isn't loaded. */
	static Map<Integer, Integer> readHeld(ItemContainer inventory)
	{
		if (inventory == null)
			return null;
		Map<Integer, Integer> live = new HashMap<>();
		for (Item item : inventory.getItems())
			if (item.getId() >= 0 && item.getQuantity() > 0)
				live.merge(GauntletIds.item(item.getId()), item.getQuantity(), Integer::sum);
		return live;
	}

	/** The recipe's output icon: the first visible descendant showing an item. */
	static Widget findItem(Widget widget, Set<Widget> visited) { return findItem(widget, -1, visited); }

	/** The first visible descendant showing this item, or any item when itemId is -1. */
	static Widget findItem(Widget widget, int itemId, Set<Widget> visited)
	{
		if (widget == null || !visited.add(widget) || widget.isHidden())
			return null;
		if (itemId == -1 ? widget.getItemId() > 0 : widget.getItemId() == itemId)
			return widget;
		Widget[][] groups = {widget.getDynamicChildren(), widget.getStaticChildren(), widget.getNestedChildren()};
		for (Widget[] children : groups)
		{
			if (children == null)
				continue;
			for (Widget child : children)
			{
				Widget match = findItem(child, itemId, visited);
				if (match != null)
					return match;
			}
		}
		return null;
	}
}
