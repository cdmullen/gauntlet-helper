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

package com.gauntlethelper.record;

import com.gauntlethelper.config.*;
import java.util.*;
import lombok.*;
import net.runelite.client.config.*;

/**
 * One tick of attempt-recorder data, built on the client thread from plain values. Values are compared with the
 * previous frame and written only when they change; sets are written as additions and removals.
 */
@RequiredArgsConstructor
public final class AttemptFrame
{
	private static final String DELTA = "=";
	private static final String SAME = ".";
	final int tick;
	public final Map<String, Object> values = new LinkedHashMap<>();
	public final Map<String, TreeSet<String>> sets = new LinkedHashMap<>();

	/** A scalar or list value (String, Number, Boolean or List of those). Null removes the key from the record. */
	public AttemptFrame put(String key, Object value)
	{
		values.put(key, value);
		return this;
	}

	/**
	 * An unordered set of observation strings, recorded as additions/removals against the previous frame. Identical
	 * members (cooked fish dropped together share id, tile and despawn tick) become one member with " n=count".
	 */
	public AttemptFrame set(String key, Collection<String> members)
	{
		Map<String, Integer> counts = new TreeMap<>();
		for (String member : members)
			counts.merge(member, 1, Integer::sum);
		TreeSet<String> set = new TreeSet<>();
		for (Map.Entry<String, Integer> entry : counts.entrySet())
			set.add(entry.getValue() == 1 ? entry.getKey() : entry.getKey() + " n=" + entry.getValue());
		sets.put(key, set);
		return this;
	}

	/**
	 * Collision flags as "WxH:" then "flags*count" runs, x-major (every y of column 0, then column 1, ...). A
	 * scene of mostly open or blocked floor shrinks to a few hundred runs.
	 */
	public static String encodeRunLength(int[][] flags)
	{
		StringBuilder text = new StringBuilder();
		text.append(flags.length).append('x').append(flags.length == 0 ? 0 : flags[0].length).append(':');
		int run = 0;
		int value = 0;
		for (int[] column : flags)
		{
			for (int flag : column)
			{
				if (run > 0 && flag == value)
				{
					run++;
					continue;
				}
				if (run > 0)
					text.append(value).append('*').append(run).append(',');
				value = flag;
				run = 1;
			}
		}
		if (run > 0)
			text.append(value).append('*').append(run);
		return text.toString();
	}

	/** The flags {@link #encodeRunLength} wrote, as the x-major grid. */
	public static int[][] decodeRunLength(String text)
	{
		int colon = text.indexOf(':');
		String[] size = text.substring(0, colon).split("x");
		int width = Integer.parseInt(size[0]);
		int height = Integer.parseInt(size[1]);
		int[][] flags = new int[width][height];
		int cell = 0;
		for (String run : text.substring(colon + 1).split(","))
		{
			if (run.isEmpty())
				continue;
			int star = run.indexOf('*');
			int value = Integer.parseInt(run.substring(0, star));
			int count = Integer.parseInt(run.substring(star + 1));
			for (int i = 0; i < count; i++, cell++)
				flags[cell / height][cell % height] = value;
		}
		return flags;
	}

	/**
	 * A run-length map as the changes from the previous one: "=dx,dy:" then runs of "value*count" or ".*count",
	 * a dot meaning the flags the previous map holds dx,dy cells away (the scene base moved by that much, so it is
	 * the same world tile). Null when the maps differ in size, the current map isn't in {@link #encodeRunLength}'s
	 * own form (so a reader could not rebuild it exactly) or the full map is no longer.
	 */
	public static String encodeDelta(String previous, String current, int dx, int dy)
	{
		int[][] before = decodeRunLength(previous);
		int[][] now = decodeRunLength(current);
		if (before.length != now.length || before.length > 0 && before[0].length != now[0].length || !encodeRunLength(now).equals(current))
			return null;
		StringBuilder text = new StringBuilder().append(DELTA).append(dx).append(',').append(dy).append(':');
		int run = 0;
		String value = null;
		int height = now.length == 0 ? 0 : now[0].length;
		for (int x = 0; x < now.length; x++)
		{
			for (int y = 0; y < height; y++)
			{
				int fromX = x + dx;
				int fromY = y + dy;
				boolean same = fromX >= 0 && fromY >= 0 && fromX < now.length && fromY < height && before[fromX][fromY] == now[x][y];
				String token = same ? SAME : Integer.toString(now[x][y]);
				if (run > 0 && token.equals(value))
				{
					run++;
					continue;
				}
				if (run > 0)
					text.append(value).append('*').append(run).append(',');
				value = token;
				run = 1;
			}
		}
		if (run > 0)
			text.append(value).append('*').append(run);
		return text.length() < current.length() ? text.toString() : null;
	}

	/**
	 * Every setting as ConfigManager stores it (colors as ARGB integers, enums by name), keyed by keyName. The client
	 * stores each setting's default when the plugin loads, so a setting never changed is there too.
	 */
	public static Map<String, String> readConfigValues(ConfigManager manager, GauntletHelperConfig config)
	{
		Map<String, String> values = new TreeMap<>();
		ConfigDescriptor descriptor = manager.getConfigDescriptor(config);
		for (ConfigItemDescriptor item : descriptor.getItems())
		{
			String value = manager.getConfiguration(descriptor.getGroup().value(), item.key());
			if (value != null)
				values.put(item.key(), value);
		}
		return values;
	}

	/** List helper for small integer tuples such as a world point. */
	public static List<Integer> ints(int... values)
	{
		List<Integer> result = new ArrayList<>(values.length);
		for (int value : values)
			result.add(value);
		return result;
	}
}
