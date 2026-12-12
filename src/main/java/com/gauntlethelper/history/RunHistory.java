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

import com.gauntlethelper.*;
import com.gauntlethelper.config.*;
import com.gauntlethelper.game.*;
import com.gauntlethelper.record.*;
import com.google.gson.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.inject.*;
import javax.swing.*;
import lombok.*;
import lombok.extern.slf4j.*;
import net.runelite.api.*;
import net.runelite.client.callback.*;
import net.runelite.client.eventbus.*;
import net.runelite.client.events.*;
import net.runelite.client.ui.*;
import net.runelite.client.util.*;

import static java.nio.file.StandardOpenOption.*;

/**
 * Setting Track performance: saves each finished Hunllef fight as one JSON line, in a file for each Gauntlet. Setting
 * Performance panel: a side panel with a Gauntlet's recent fights, whose button builds that Gauntlet's report page from its
 * file and copies the page's path. Everything stays in the plugin's history folder; files are read and written on
 * RuneLite's executor, and a failure there is logged and goes no further.
 */
@Slf4j
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
public final class RunHistory
{
	private final GauntletHelperPlugin plugin;
	private final Client client;
	private final ClientThread clientThread;
	private final GauntletHelperConfig config;
	private final Gson gson;
	private final EventBus eventBus;
	private final ClientToolbar toolbar;
	private final ScheduledExecutorService executor;
	private PerformancePanel panel;
	private NavigationButton button;
	private AttemptRecorder.DirectoryProvider directory;
	private FightTracker tracker;
	/** The system clipboard when null; a test puts its own here. */
	Clipboard clipboard;

	/** One piece of file work in the history folder. */
	private interface Task
	{
		void run(Filepath folder) throws IOException;
	}

	/** A new tracker each time, so a fight under way when the plugin starts is never counted. */
	public void start(AttemptRecorder.DirectoryProvider directory)
	{
		this.directory = directory;
		tracker = new FightTracker(plugin, client, config, this::save);
		panel = new PerformancePanel(this, config);
		button = NavigationButton.builder()
				.icon(ImageUtil.loadImageResource(RunHistory.class, "panel_icon.png"))
				.tooltip("Gauntlet performance")
				.priority(8)
				.panel(panel)
				.build();
		eventBus.register(tracker);
		eventBus.register(this);
		updateButton();
	}

	public void stop()
	{
		eventBus.unregister(tracker);
		eventBus.unregister(this);
		toolbar.removeNavigation(button);
		// Its state belongs to the client thread, and a restart replaces the field before this runs.
		clientThread.invoke(tracker::end);
	}

	RunStats getLastRun() { return tracker.getLastRun(); }

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!GauntletHelperConfig.GROUP.equals(event.getGroup()))
			return;
		updateButton();
		if (config.showPerformancePanel() && "reportWrongAttacksAsLostTicks".equals(event.getKey()))
		{
			SwingUtilities.invokeLater(panel::rebuild);
			execute(this::rebuildReports);
		}
	}

	/** Only the pages already written, so one open in the browser is up to date after a refresh. */
	private void rebuildReports(Filepath folder) throws IOException
	{
		for (GauntletMode mode : GauntletMode.values())
		{
			if (getFile(folder, mode, ".html").exists())
				buildReport(folder, mode);
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event) { updateButton(); }

	/** The sidebar ignores a button it already has, and removing one it doesn't. */
	private void updateButton()
	{
		if (config.showPerformancePanel())
			toolbar.addNavigation(button);
		else
			toolbar.removeNavigation(button);
	}

	/** Each line starts with the line break, so one cut short by a crash can't spoil the next. */
	void save(GauntletMode mode, RunStats run)
	{
		execute(folder ->
		{
			getFile(folder, mode, ".jsonl").write("\n" + gson.toJson(run), CREATE, APPEND);
			if (config.showPerformancePanel())
			{
				updatePanel(folder, mode);
				// A page already open in the browser is up to date after a refresh.
				buildReport(folder, mode);
			}
		});
	}

	/** Shows a Gauntlet's runs in the panel, for null the one played last. */
	void load(GauntletMode mode) { execute(folder -> updatePanel(folder, mode == null ? findLatest(folder) : mode)); }

	private void updatePanel(Filepath folder, GauntletMode mode) throws IOException
	{
		List<RunStats> runs = readRuns(getFile(folder, mode, ".jsonl"));
		SwingUtilities.invokeLater(() -> panel.setRuns(mode, runs));
	}

	/** Copies the page's path for the player to paste into a browser: a Plugin Hub plugin can't open a local file. */
	void copyReportPath(GauntletMode mode)
	{
		execute(folder ->
		{
			Filepath report;
			try
			{
				report = buildReport(folder, mode);
			}
			catch (IOException | RuntimeException e)
			{
				SwingUtilities.invokeLater(() -> panel.showResult("Couldn't write the report"));
				throw e;
			}
			copy(new StringSelection(report.toString()), 5);
		});
	}

	/**
	 * Windows refuses the clipboard while another program holds it, usually for a moment, so a busy one is tried again
	 * 100 ms later, scheduled rather than slept so the shared executor stays free.
	 */
	private void copy(StringSelection path, int tries)
	{
		try
		{
			(clipboard != null ? clipboard : Toolkit.getDefaultToolkit().getSystemClipboard()).setContents(path, null);
			SwingUtilities.invokeLater(() -> panel.showResult("Copied, paste in browser"));
		}
		catch (IllegalStateException e)
		{
			if (tries > 1)
				executor.schedule(() -> copy(path, tries - 1), 100, TimeUnit.MILLISECONDS);
			else
			{
				log.warn("Wrote the Gauntlet performance report but the clipboard stayed busy: {}", e.getMessage());
				SwingUtilities.invokeLater(() -> panel.showResult("Couldn't copy, try again"));
			}
		}
	}

	private void execute(Task task)
	{
		executor.execute(() ->
		{
			try
			{
				Filepath folder = directory.get();
				folder.createDirectories();
				task.run(folder);
			}
			catch (IOException | RuntimeException e)
			{
				log.warn("Could not read or write the Gauntlet performance report", e);
			}
		});
	}

	/** The Gauntlet whose runs were saved last; Corrupted when neither has any. */
	static GauntletMode findLatest(Filepath folder) throws IOException
	{
		Filepath corrupted = getFile(folder, GauntletMode.CORRUPTED, ".jsonl");
		Filepath regular = getFile(folder, GauntletMode.REGULAR, ".jsonl");
		return regular.exists() && (!corrupted.exists() || regular.getLastModifiedTime().compareTo(corrupted.getLastModifiedTime()) > 0)
				? GauntletMode.REGULAR : GauntletMode.CORRUPTED;
	}

	private static Filepath getFile(Filepath folder, GauntletMode mode, String extension)
	{
		return folder.joinSegment((mode == GauntletMode.REGULAR ? "gauntlet" : "corrupted-gauntlet") + extension);
	}

	/** Writes the report page: the template with the saved runs and Chart.js put in, so it opens without a connection. */
	Filepath buildReport(Filepath folder, GauntletMode mode) throws IOException
	{
		String page = readResource("report.html")
				.replace("{title}", mode == GauntletMode.REGULAR ? "Gauntlet Performance" : "Corrupted Gauntlet Performance")
				.replace("/*reportWrongAttacksAsLostTicks*/false", String.valueOf(config.reportWrongAttacksAsLostTicks()))
				.replace("/*runs*/[]", gson.toJson(readRuns(getFile(folder, mode, ".jsonl"))))
				.replace("/*chart.js*/", readResource("chart.umd.min.js"));
		Filepath report = getFile(folder, mode, ".html");
		report.write(page);
		return report;
	}

	/** The saved runs, oldest first. A line that can't be read is skipped, and the rest stay. */
	private List<RunStats> readRuns(Filepath file) throws IOException
	{
		List<RunStats> runs = new ArrayList<>();
		if (!file.exists())
			return runs;
		try (BufferedReader lines = file.openBufferedReader())
		{
			for (String line = lines.readLine(); line != null; line = lines.readLine())
			{
				try
				{
					RunStats run = gson.fromJson(line, RunStats.class);
					if (run != null)
						runs.add(run);
				}
				catch (JsonParseException e)
				{
					log.warn("Skipped an unreadable line in the Gauntlet performance report's runs {}", file);
				}
			}
		}
		return runs;
	}

	private static String readResource(String name) throws IOException
	{
		try (InputStream resource = RunHistory.class.getResourceAsStream(name))
		{
			return new String(resource.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
