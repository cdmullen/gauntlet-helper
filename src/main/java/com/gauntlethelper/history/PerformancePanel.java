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

import com.gauntlethelper.config.*;
import com.gauntlethelper.game.*;
import java.awt.*;
import java.awt.event.*;
import java.text.*;
import java.util.List;
import java.util.stream.*;
import javax.swing.*;
import javax.swing.border.*;
import net.runelite.client.ui.*;

/**
 * Setting Performance panel: one Gauntlet's finished Hunllef fights, summed up, the newest of them listed, and a button for
 * the full report. Used on Swing's event thread; RunHistory reads the runs.
 */
final class PerformancePanel extends PluginPanel
{
	private static final int RECENT_FIGHTS = 10;
	private static final String COPY_REPORT = "Copy report path";

	private final RunHistory history;
	private final GauntletHelperConfig config;
	private final JComboBox<String> gauntlet = new JComboBox<>(new String[]{"Corrupted Gauntlet", "The Gauntlet"});
	private final JButton report = new JButton(COPY_REPORT);
	private final JPanel fights = new JPanel(new DynamicGridLayout(0, 1, 0, 5));
	private GauntletMode mode = GauntletMode.CORRUPTED;
	private List<RunStats> runs = List.of();

	PerformancePanel(RunHistory history, GauntletHelperConfig config)
	{
		this.history = history;
		this.config = config;
		gauntlet.addItemListener(event ->
		{
			GauntletMode chosen = GauntletMode.values()[gauntlet.getSelectedIndex()];
			if (event.getStateChange() == ItemEvent.SELECTED && chosen != mode)
				history.load(chosen);
		});
		report.setToolTipText("Every fight, with charts. Paste the path into your browser to open it");
		report.addActionListener(event -> history.copyReportPath(GauntletMode.values()[gauntlet.getSelectedIndex()]));
		add(gauntlet);
		add(report);
		add(fights);
		rebuild();
	}

	@Override
	public void onActivate() { history.load(null); }

	/** The runs are oldest first. */
	void setRuns(GauntletMode mode, List<RunStats> runs)
	{
		this.mode = mode;
		this.runs = runs;
		gauntlet.setSelectedIndex(mode.ordinal());
		rebuild();
	}

	/** Says on the button for a few seconds that the path is on the clipboard. */
	void showCopied()
	{
		report.setText("Copied, paste in browser");
		Timer timer = new Timer(4000, event -> report.setText(COPY_REPORT));
		timer.setRepeats(false);
		timer.start();
	}

	/** The average is over successful fights only, as in the report. */
	void rebuild()
	{
		boolean countWrongAttacks = config.reportWrongAttacksAsLostTicks();
		List<RunStats> successes = runs.stream().filter(run -> run.success).collect(Collectors.toList());
		fights.removeAll();
		JPanel summary = addCard();
		addRow(summary, "Fights", runs.size(), ColorScheme.TEXT_COLOR);
		addRow(summary, "Successes", successes.size(), ColorScheme.PROGRESS_COMPLETE_COLOR);
		addRow(summary, "Deaths", runs.size() - successes.size(), ColorScheme.PROGRESS_ERROR_COLOR);
		double average = successes.stream().mapToDouble(run -> run.getUsedPercent(countWrongAttacks)).average().orElse(0);
		addRow(summary, "Average efficiency", successes.isEmpty() ? "-" : formatPercent(average), ColorScheme.TEXT_COLOR);
		fights.add(new JLabel(runs.isEmpty() ? "No fights yet" : "Recent fights"));
		for (int i = runs.size() - 1; i >= Math.max(0, runs.size() - RECENT_FIGHTS); i--)
		{
			RunStats run = runs.get(i);
			JPanel card = addCard();
			addRow(card, formatDate(run.date, System.currentTimeMillis()), run.success ? "Success" : "Death",
					run.success ? ColorScheme.PROGRESS_COMPLETE_COLOR : ColorScheme.PROGRESS_ERROR_COLOR);
			addRow(card, run.totalTicks + " ticks", formatPercent(run.getUsedPercent(countWrongAttacks)), ColorScheme.TEXT_COLOR);
		}
		fights.revalidate();
		fights.repaint();
	}

	/** With the time for a fight in the year of {@code now}, and the year for any other. */
	static String formatDate(long date, long now)
	{
		DateFormat year = new SimpleDateFormat("yyyy");
		return new SimpleDateFormat(year.format(date).equals(year.format(now)) ? "MMM d, h:mm a" : "MMM d, yyyy").format(date);
	}

	private static String formatPercent(double percent) { return String.format("%.1f%%", percent); }

	private JPanel addCard()
	{
		JPanel card = new JPanel(new DynamicGridLayout(0, 1, 0, 3));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(new EmptyBorder(5, 5, 5, 5));
		fights.add(card);
		return card;
	}

	private static void addRow(JPanel card, String label, Object value, Color color)
	{
		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		JLabel right = new JLabel(value.toString());
		right.setForeground(color);
		row.add(new JLabel(label), BorderLayout.WEST);
		row.add(right, BorderLayout.EAST);
		card.add(row);
	}
}
