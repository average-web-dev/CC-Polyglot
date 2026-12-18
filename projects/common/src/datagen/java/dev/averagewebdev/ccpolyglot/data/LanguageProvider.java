// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import com.google.gson.JsonObject;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.core.metrics.Metric;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.command.arguments.ComputerSelector;
import dev.averagewebdev.ccpolyglot.shared.computer.metrics.basic.Aggregate;
import dev.averagewebdev.ccpolyglot.shared.computer.metrics.basic.AggregatedMetric;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigFile;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigSpec;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketActions;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.HandNames;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public final class LanguageProvider implements DataProvider {
    private final PackOutput output;
    private final CompletableFuture<HolderLookup.Provider> registries;

    private final Map<String, String> translations = new HashMap<>();

    public LanguageProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        this.output = output;
        this.registries = registries;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cachedOutput) {
        addTranslations();

        return registries.thenCompose(registries -> {
            getExpectedKeys(registries).forEach(x -> {
                if (!translations.containsKey(x)) throw new IllegalStateException("No translation for " + x);
            });

            var json = new JsonObject();
            for (var pair : translations.entrySet()) json.addProperty(pair.getKey(), pair.getValue());
            return DataProvider.saveStable(cachedOutput, json, output.getOutputFolder().resolve("assets/" + CCPolyglotAPI.MOD_ID + "/lang/en_us.json"));
        });
    }

    @Override
    public String getName() {
        return "Languages";
    }

    private void addTranslations() {
        add("itemGroup.cc_polyglot", "CC: Polyglot");

        // Blocks and items
        add(ModRegistry.Items.COMPUTER_NORMAL.get(), "Computer");
        add(ModRegistry.Items.COMPUTER_ADVANCED.get(), "Advanced Computer");
        add(ModRegistry.Items.COMPUTER_COMMAND.get(), "Command Computer");

        add(ModRegistry.Items.DISK_DRIVE.get(), "Disk Drive");
        add(ModRegistry.Items.PRINTER.get(), "Printer");
        add(ModRegistry.Items.TANK.get(), "Fluid Tank");
        add(ModRegistry.Items.TANK.get().getDescriptionId() + ".empty", "Empty (holds %s mB)");
        add(ModRegistry.Items.TANK.get().getDescriptionId() + ".contents", "%s: %s / %s mB");
        add(ModRegistry.Items.MULTI_TANK.get(), "Multi-Tank");
        add(ModRegistry.Items.MULTI_TANK.get().getDescriptionId() + ".empty", "Empty (holds %s mB of up to %s fluids)");
        add(ModRegistry.Items.MULTI_TANK.get().getDescriptionId() + ".fluid", "%s: %s mB");
        add(ModRegistry.Items.MULTI_TANK.get().getDescriptionId() + ".total", "%s / %s mB");
        add(TurtleItem.ENERGY_TOOLTIP, "Energy: %s / %s");
        add(ModRegistry.Items.MECHANICAL_HAND.get(), "Mechanical Hand");
        add(ModRegistry.Items.POCKET_CHARGER.get(), "Pocket Charger");
        add(ModRegistry.Items.SPEAKER.get(), "Speaker");
        add(ModRegistry.Items.MONITOR_NORMAL.get(), "Monitor");
        add(ModRegistry.Items.MONITOR_ADVANCED.get(), "Advanced Monitor");
        add(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get(), "Wireless Modem");
        add(ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get(), "Ender Modem");
        add(ModRegistry.Items.WIRED_MODEM.get(), "Wired Modem");
        add(ModRegistry.Items.CABLE.get(), "Networking Cable");
        add(ModRegistry.Items.WIRED_MODEM_FULL.get(), "Wired Modem");
        add(ModRegistry.Items.REDSTONE_RELAY.get(), "Redstone Relay");

        add(ModRegistry.Items.TURTLE_NORMAL.get(), "Turtle");
        add(ModRegistry.Blocks.TURTLE_NORMAL.get().getDescriptionId() + ".upgraded", "%s Turtle");

        add(ModRegistry.Items.TURTLE_ADVANCED.get(), "Advanced Turtle");
        add(ModRegistry.Blocks.TURTLE_ADVANCED.get().getDescriptionId() + ".upgraded", "Advanced %s Turtle");

        add(ModRegistry.Items.TURTLE_NETHERITE.get(), "Netherite Turtle");
        add(ModRegistry.Blocks.TURTLE_NETHERITE.get().getDescriptionId() + ".upgraded", "Netherite %s Turtle");

        add(ModRegistry.Items.DISK.get(), "Floppy Disk");
        add(ModRegistry.Items.PRINTED_PAGE.get(), "Printed Page");
        add(ModRegistry.Items.PRINTED_PAGES.get(), "Printed Pages");
        add(ModRegistry.Items.PRINTED_BOOK.get(), "Printed Book");

        add(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), "Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get().getDescriptionId() + ".upgraded", "%s Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), "Advanced Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get().getDescriptionId() + ".upgraded", "Advanced %s Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get(), "Netherite Pocket Computer");
        add(ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get().getDescriptionId() + ".upgraded", "Netherite %s Pocket Computer");

        // Tags (for EMI)
        add(CCPolyglotTags.Items.COMPUTER, "Computers");
        add(CCPolyglotTags.Items.TURTLE, "Turtles");
        add(CCPolyglotTags.Items.WIRED_MODEM, "Wired modems");
        add(CCPolyglotTags.Items.MONITOR, "Monitors");
        add(CCPolyglotTags.Items.DISKS, "Disks");
        add(CCPolyglotTags.Items.POCKET_COMPUTERS, "Pocket Computers");
        add(CCPolyglotTags.Items.DYEABLE, "Dyable items");

        // Turtle/pocket upgrades
        add(HandNames.MELEE, "Melee");
        add(HandNames.DIGGING, "Digging");
        add(HandNames.MINING, "Mining");
        add(HandNames.FELLING, "Felling");
        add(HandNames.FARMING, "Farming");
        add(HandNames.SHEARING, "Shearing");
        add(HandNames.HANDY, "Handy");
        add("upgrade.cc_polyglot.wireless_modem_normal.adjective", "Wireless");
        add("upgrade.cc_polyglot.wireless_modem_advanced.adjective", "Ender");
        add("upgrade.cc_polyglot.speaker.adjective", "Noisy");
        add("upgrade.cc_polyglot.compass.adjective", "Navigating");
        add("upgrade.cc_polyglot.recovery_compass.adjective", "Recovering");
        add(TurtleEquipment.ADJECTIVE, "Equipped");

        add("chat.cc_polyglot.wired_modem.peripheral_connected", "Peripheral \"%s\" connected to network");
        add("chat.cc_polyglot.wired_modem.peripheral_disconnected", "Peripheral \"%s\" disconnected from network");

        // Commands
        add("commands.cc_polyglot.synopsis", "Various commands for controlling computers.");
        add("commands.cc_polyglot.desc", "The /ccpolyglot command provides various debugging and administrator tools for controlling and interacting with computers.");
        add("commands.cc_polyglot.help.synopsis", "Provide help for a specific command");
        add("commands.cc_polyglot.help.desc", "Displays this help message");
        add("commands.cc_polyglot.help.no_children", "%s has no sub-commands");
        add("commands.cc_polyglot.help.no_command", "No such command '%s'");
        add("commands.cc_polyglot.dump.synopsis", "Display the status of computers.");
        add("commands.cc_polyglot.dump.desc", "Display the status of all computers or specific information about one computer. You can specify the computer's instance id (e.g. 123), computer id (e.g #123) or label (e.g. \"@My Computer\").");
        add("commands.cc_polyglot.dump.action", "View more info about this computer");
        add("commands.cc_polyglot.dump.open_path", "View this computer's files");
        add("commands.cc_polyglot.shutdown.synopsis", "Shutdown computers remotely.");
        add("commands.cc_polyglot.shutdown.desc", "Shutdown the listed computers or all if none are specified. You can specify the computer's instance id (e.g. 123), computer id (e.g #123) or label (e.g. \"@My Computer\").");
        add("commands.cc_polyglot.shutdown.done", "Shutdown %s/%s computers");
        add("commands.cc_polyglot.turn_on.synopsis", "Turn computers on remotely.");
        add("commands.cc_polyglot.turn_on.desc", "Turn on the listed computers. You can specify the computer's instance id (e.g. 123), computer id (e.g #123) or label (e.g. \"@My Computer\").");
        add("commands.cc_polyglot.turn_on.done", "Turned on %s/%s computers");
        add("commands.cc_polyglot.tp.synopsis", "Teleport to a specific computer.");
        add("commands.cc_polyglot.tp.desc", "Teleport to the location of a computer. You can either specify the computer's instance id (e.g. 123) or computer id (e.g #123).");
        add("commands.cc_polyglot.tp.action", "Teleport to this computer");
        add("commands.cc_polyglot.view.synopsis", "View the terminal of a computer.");
        add("commands.cc_polyglot.view.desc", "Open the terminal of a computer, allowing remote control of a computer. This does not provide access to turtle's inventories. You can either specify the computer's instance id (e.g. 123) or computer id (e.g #123).");
        add("commands.cc_polyglot.view.action", "View this computer");
        add("commands.cc_polyglot.view.not_player", "Cannot open terminal for non-player");
        add("commands.cc_polyglot.log.synopsis", "Write a log of computers for debugging.");
        add("commands.cc_polyglot.log.desc", "Make computers write what their consoles show, the processes they start and how these end, and errors with their stack to a plain text file: <world>/cc_polyglot/logs/computer-<id>.log. The switch lasts until the server restarts; the server option log_computers logs every computer. You can specify the computer's instance id (e.g. 123), computer id (e.g #123) or label (e.g. \"@My Computer\").");
        add("commands.cc_polyglot.log.on.synopsis", "Start logging computers.");
        add("commands.cc_polyglot.log.on.desc", "Start logging the listed computers, or all if none are specified.");
        add("commands.cc_polyglot.log.on.done", "Logging %s computers to %s");
        add("commands.cc_polyglot.log.off.synopsis", "Stop logging computers.");
        add("commands.cc_polyglot.log.off.desc", "Stop logging the listed computers, or all if none are specified, even if log_computers is on.");
        add("commands.cc_polyglot.log.off.done", "Stopped logging %s computers");
        add("commands.cc_polyglot.log.status.synopsis", "Show which computers write a log.");
        add("commands.cc_polyglot.log.status.desc", "Show whether the listed computers, or all if none are specified, write a log, and where to.");
        add("commands.cc_polyglot.log.status.on", "Computer %s logs to %s");
        add("commands.cc_polyglot.log.status.off", "Computer %s does not log");
        add("commands.cc_polyglot.log.status.none", "No computers");
        add("commands.cc_polyglot.track.synopsis", "Track execution times for computers.");
        add("commands.cc_polyglot.track.desc", "Track how long computers execute for, as well as how many events they handle. This presents information in a similar way to /forge track and can be useful for diagnosing lag.");
        add("commands.cc_polyglot.track.start.synopsis", "Start tracking all computers");
        add("commands.cc_polyglot.track.start.desc", "Start tracking all computers' execution times and event counts. This will discard the results of previous runs.");
        add("commands.cc_polyglot.track.start.stop", "Run %s to stop tracking and view the results");
        add("commands.cc_polyglot.track.stop.synopsis", "Stop tracking all computers");
        add("commands.cc_polyglot.track.stop.desc", "Stop tracking all computers' events and execution times");
        add("commands.cc_polyglot.track.stop.action", "Click to stop tracking");
        add("commands.cc_polyglot.track.stop.not_enabled", "Not currently tracking computers");
        add("commands.cc_polyglot.track.dump.synopsis", "Dump the latest track results");
        add("commands.cc_polyglot.track.dump.desc", "Dump the latest results of computer tracking.");
        add("commands.cc_polyglot.track.dump.no_timings", "No timings available");
        add("commands.cc_polyglot.track.dump.computer", "Computer");
        add("commands.cc_polyglot.queue.synopsis", "Send a computer_command event to a command computer");
        add("commands.cc_polyglot.queue.desc", "Send a computer_command event to a command computer, passing through the additional arguments. This is mostly designed for map makers, acting as a more computer-friendly version of /trigger. Any player can run the command, which would most likely be done through a text component's click event.");

        add("commands.cc_polyglot.generic.yes", "Y");
        add("commands.cc_polyglot.generic.no", "N");
        add("commands.cc_polyglot.generic.exception", "Unhandled exception (%s)");
        add("commands.cc_polyglot.generic.additional_rows", "%d additional rows…");

        // Argument types
        add("argument.cc_polyglot.computer.instance", "Unique instance ID");
        add("argument.cc_polyglot.computer.id", "Computer ID");
        add("argument.cc_polyglot.computer.label", "Computer label");
        add("argument.cc_polyglot.computer.distance", "Distance to entity");
        add("argument.cc_polyglot.computer.family", "Computer family");

        // Exceptions
        add("argument.cc_polyglot.computer.no_matching", "No computers matching '%s'");
        add("argument.cc_polyglot.computer.many_matching", "Multiple computers matching '%s' (instances %s)");
        add("argument.cc_polyglot.tracking_field.no_field", "Unknown field '%s'");
        add("argument.cc_polyglot.argument_expected", "Argument expected");
        add("argument.cc_polyglot.unknown_computer_family", "Unknown computer family '%s'");

        // Metrics
        add(Metrics.COMPUTER_TASKS, "Tasks");
        add(Metrics.SERVER_TASKS, "Server tasks");
        add(Metrics.PERIPHERAL_OPS, "Peripheral calls");
        add(Metrics.FS_OPS, "Filesystem operations");
        add(Metrics.HTTP_REQUESTS, "HTTP requests");
        add(Metrics.HTTP_UPLOAD, "HTTP upload");
        add(Metrics.HTTP_DOWNLOAD, "HTTP download");
        add(Metrics.WEBSOCKET_INCOMING, "Websocket incoming");
        add(Metrics.WEBSOCKET_OUTGOING, "Websocket outgoing");
        add(Metrics.TURTLE_OPS, "Turtle operations");

        add(AggregatedMetric.TRANSLATION_PREFIX + Aggregate.MAX.id(), "%s (max)");
        add(AggregatedMetric.TRANSLATION_PREFIX + Aggregate.AVG.id(), "%s (avg)");
        add(AggregatedMetric.TRANSLATION_PREFIX + Aggregate.COUNT.id(), "%s (count)");

        // Key mappings
        add(PocketActions.KEY_CATEGORY, "CC: Polyglot");
        for (var action = 1; action <= PocketActions.COUNT; action++) add(PocketActions.keyName(action), "Pocket Action " + action);

        // Additional UI elements
        add("gui.cc_polyglot.terminal", "Computer terminal");
        add("gui.cc_polyglot.tooltip.copy", "Copy to clipboard");
        add("gui.cc_polyglot.tooltip.computer_id", "Computer ID: %s");
        add("gui.cc_polyglot.tooltip.disk_id", "Disk ID: %s");
        add("gui.cc_polyglot.tooltip.turn_on", "Turn this computer on");
        add("gui.cc_polyglot.tooltip.turn_off", "Turn this computer off");
        add("gui.cc_polyglot.tooltip.turn_off.key", "Hold Ctrl+S");
        add("gui.cc_polyglot.tooltip.terminate", "Stop the currently running code");
        add("gui.cc_polyglot.turtle.energy", "Energy: %s / %s FE");
        add("gui.cc_polyglot.turtle.flame.burning", "Burning: %s%% left");
        add("gui.cc_polyglot.turtle.flame.fed", "Fed by a tank module");
        add("gui.cc_polyglot.turtle.flame.out", "The burner is out");
        add("gui.cc_polyglot.turtle.flame.paused", "Paused while the turtle is full");
        add("gui.cc_polyglot.turtle.page.terminal", "Terminal");
        add("gui.cc_polyglot.turtle.page.modules", "Modules & Upgrades");
        add("gui.cc_polyglot.turtle.page.crafting", "Crafting");
        add("gui.cc_polyglot.turtle.crafting", "Crafting");
        add("gui.cc_polyglot.turtle.upgrades", "Upgrades %s / %s");
        add("gui.cc_polyglot.turtle.modules", "Modules %s / %s");
        add("gui.cc_polyglot.upload.failed", "Upload Failed");
        add("gui.cc_polyglot.upload.failed.computer_off", "You must turn the computer on before uploading files.");
        add("gui.cc_polyglot.upload.failed.too_much", "Your files are too large to be uploaded.");
        add("gui.cc_polyglot.upload.failed.name_too_long", "File names are too long to be uploaded.");
        add("gui.cc_polyglot.upload.failed.too_many_files", "Cannot upload this many files.");
        add("gui.cc_polyglot.upload.failed.generic", "Uploading files failed (%s)");
        add("gui.cc_polyglot.upload.failed.corrupted", "Files corrupted when uploading. Please try again.");
        add("gui.cc_polyglot.upload.no_response", "Transferring Files");
        add("gui.cc_polyglot.upload.no_response.msg", "Your computer has not used your transferred files. You may need to run the %s program and try again.");
        add("gui.cc_polyglot.pocket_computer_overlay", "Pocket computer open. Press ESC to close.");

        // Jade's tooltip and its switches (shared/integration/jade)
        add("gui.cc_polyglot.jade.upgrade", "Upgrade: %s");
        add("gui.cc_polyglot.jade.module", "Module: %s");
        add("gui.cc_polyglot.jade.left_hand", "Left hand: %s");
        add("gui.cc_polyglot.jade.right_hand", "Right hand: %s");
        add("config.jade.plugin_cc_polyglot.computer", "Computer ID");
        add("config.jade.plugin_cc_polyglot.turtle_upgrades", "Turtle upgrades, modules and hands");
        add("config.jade.plugin_cc_polyglot.disk_drive", "Disk ID in a disk drive");

        // NeoForge's config screen: its title, and a button and a screen per config file (the file name's runs of other
        // characters than letters and digits become dots). Without them it falls back to "Server Settings" & co.
        var configScreen = CCPolyglotAPI.MOD_ID + ".configuration.";
        add(configScreen + "title", "CC: Polyglot configuration");
        add(configScreen + "section.cc.polyglot.server.toml", "Server settings");
        add(configScreen + "section.cc.polyglot.server.toml.title", "CC: Polyglot server settings");
        add(configScreen + "section.cc.polyglot.client.toml", "Client settings");
        add(configScreen + "section.cc.polyglot.client.toml.title", "CC: Polyglot client settings");

        // Config options
        addConfigEntry(ConfigSpec.computerSpaceLimit, "Computer space limit (bytes)");
        addConfigEntry(ConfigSpec.floppySpaceLimit, "Floppy Disk space limit (bytes)");
        addConfigEntry(ConfigSpec.uploadMaxSize, "File upload size limit (bytes)");
        addConfigEntry(ConfigSpec.maximumFilesOpen, "Maximum files open per computer");
        addConfigEntry(ConfigSpec.defaultComputerSettings, "Default Computer settings");
        addConfigEntry(ConfigSpec.logComputerErrors, "Log computer errors");
        addConfigEntry(ConfigSpec.logComputers, "Log computers");
        addConfigEntry(ConfigSpec.commandRequireCreative, "Command computers require creative");
        addConfigEntry(ConfigSpec.itemComponents, "Show item components");
        addConfigEntry(ConfigSpec.disabledGenericMethods, "Disabled generic methods");

        addConfigGroup(ConfigSpec.serverSpec, "execution", "Execution");
        addConfigEntry(ConfigSpec.computerThreads, "Computer threads");
        addConfigEntry(ConfigSpec.defaultOs, "Default operating system");
        addConfigEntry(ConfigSpec.maxMainGlobalTime, "Server tick global time limit");
        addConfigEntry(ConfigSpec.maxMainComputerTime, "Server tick computer time limit");
        addConfigEntry(ConfigSpec.jsMaxStringLength, "Maximum JavaScript string length");
        addConfigEntry(ConfigSpec.jsMaxArrayBufferSize, "Maximum JavaScript ArrayBuffer size");
        addConfigEntry(ConfigSpec.advancedConsoles, "Virtual consoles (advanced computers)");
        addConfigEntry(ConfigSpec.scrollbackLines, "Scrollback lines per console");
        addConfigEntry(ConfigSpec.maxProcesses, "Maximum processes (GraalJS)");
        addConfigEntry(ConfigSpec.pipeCapacity, "Pipe capacity (bytes)");

        addConfigGroup(ConfigSpec.serverSpec, "http", "HTTP");
        addConfigEntry(ConfigSpec.httpEnabled, "Enable the HTTP API");
        addConfigEntry(ConfigSpec.httpWebsocketEnabled, "Enable websockets");
        addConfigEntry(ConfigSpec.httpRules, "Allow/deny rules");
        addConfigEntry(ConfigSpec.httpMaxRequests, "Maximum concurrent requests");
        addConfigEntry(ConfigSpec.httpMaxWebsockets, "Maximum concurrent websockets");
        addConfigGroup(ConfigSpec.serverSpec, "http.bandwidth", "Bandwidth");
        addConfigEntry(ConfigSpec.httpDownloadBandwidth, "Global download limit");
        addConfigEntry(ConfigSpec.httpUploadBandwidth, "Global upload limit");

        addConfigGroup(ConfigSpec.serverSpec, "http.proxy", "Proxy");
        addConfigEntry(ConfigSpec.httpProxyHost, "Host name");
        addConfigEntry(ConfigSpec.httpProxyPort, "Port");
        addConfigEntry(ConfigSpec.httpProxyType, "Proxy type");

        addConfigGroup(ConfigSpec.serverSpec, "peripheral", "Peripherals");
        addConfigEntry(ConfigSpec.commandBlockEnabled, "Enable command block peripheral");
        addConfigEntry(ConfigSpec.modemRange, "Modem range (default)");
        addConfigEntry(ConfigSpec.modemHighAltitudeRange, "Modem range (high-altitude)");
        addConfigEntry(ConfigSpec.modemRangeDuringStorm, "Modem range (bad weather)");
        addConfigEntry(ConfigSpec.modemHighAltitudeRangeDuringStorm, "Modem range (high-altitude, bad weather)");
        addConfigEntry(ConfigSpec.maxNotesPerTick, "Maximum notes that a computer can play at once");
        addConfigEntry(ConfigSpec.monitorBandwidth, "Monitor bandwidth");

        addConfigGroup(ConfigSpec.serverSpec, "turtle", "Turtles");
        addConfigEntry(ConfigSpec.turtlesNeedFuel, "Enable fuel");
        addConfigEntry(ConfigSpec.turtleEnergyCapacity, "Turtle energy capacity");
        addConfigEntry(ConfigSpec.advancedTurtleEnergyCapacity, "Advanced Turtle energy capacity");
        addConfigEntry(ConfigSpec.netheriteTurtleEnergyCapacity, "Netherite Turtle energy capacity");
        addConfigEntry(ConfigSpec.turtleEnergyPerMove, "Turtle energy per move");
        addConfigEntry(ConfigSpec.advancedTurtleEnergyPerMove, "Advanced Turtle energy per move");
        addConfigEntry(ConfigSpec.netheriteTurtleEnergyPerMove, "Netherite Turtle energy per move");
        addConfigEntry(ConfigSpec.turtleMoveTicks, "Turtle move ticks");
        addConfigEntry(ConfigSpec.advancedTurtleMoveTicks, "Advanced Turtle move ticks");
        addConfigEntry(ConfigSpec.netheriteTurtleMoveTicks, "Netherite Turtle move ticks");
        addConfigEntry(ConfigSpec.turtleTurnTicks, "Turtle turn ticks");
        addConfigEntry(ConfigSpec.advancedTurtleTurnTicks, "Advanced Turtle turn ticks");
        addConfigEntry(ConfigSpec.netheriteTurtleTurnTicks, "Netherite Turtle turn ticks");
        addConfigEntry(ConfigSpec.turtleActionTicks, "Turtle action ticks");
        addConfigEntry(ConfigSpec.advancedTurtleActionTicks, "Advanced Turtle action ticks");
        addConfigEntry(ConfigSpec.netheriteTurtleActionTicks, "Netherite Turtle action ticks");
        addConfigEntry(ConfigSpec.turtleFuelToEnergyFactor, "Fuel to energy factor");
        addConfigEntry(ConfigSpec.turtleBurnRate, "Turtle burn rate");
        addConfigEntry(ConfigSpec.advancedTurtleBurnRate, "Advanced Turtle burn rate");
        addConfigEntry(ConfigSpec.netheriteTurtleBurnRate, "Netherite Turtle burn rate");
        addConfigEntry(ConfigSpec.turtleMaxChargeRate, "Turtle maximum charge rate");
        addConfigEntry(ConfigSpec.turtleMaxDischargeRate, "Turtle maximum discharge rate");
        addConfigEntry(ConfigSpec.advancedTurtleMaxChargeRate, "Advanced Turtle maximum charge rate");
        addConfigEntry(ConfigSpec.netheriteTurtleMaxChargeRate, "Netherite Turtle maximum charge rate");
        addConfigEntry(ConfigSpec.advancedTurtleMaxDischargeRate, "Advanced Turtle maximum discharge rate");
        addConfigEntry(ConfigSpec.netheriteTurtleMaxDischargeRate, "Netherite Turtle maximum discharge rate");
        addConfigEntry(ConfigSpec.turtleDefaultChargeRate, "Default charge rate");
        addConfigEntry(ConfigSpec.turtleDefaultDischargeRate, "Default discharge rate");
        addConfigEntry(ConfigSpec.turtleMaxFluidFillRate, "Maximum fluid fill rate");
        addConfigEntry(ConfigSpec.turtleMaxFluidDrainRate, "Maximum fluid drain rate");
        addConfigEntry(ConfigSpec.turtleDefaultFluidFillRate, "Default fluid fill rate");
        addConfigEntry(ConfigSpec.turtleDefaultFluidDrainRate, "Default fluid drain rate");
        addConfigEntry(ConfigSpec.turtlesCanPush, "Turtles can push entities");
        addConfigEntry(ConfigSpec.turtleToolDurability, "Tool durability");
        addConfigEntry(ConfigSpec.turtleDigSpeed, "Dig speed (%)");
        addConfigEntry(ConfigSpec.turtleToolCharge, "Energy tool charge (FE)");

        addConfigGroup(ConfigSpec.serverSpec, "pocket", "Pocket Computers");
        addConfigEntry(ConfigSpec.pocketPlayerAccess, "Player access");

        addConfigGroup(ConfigSpec.serverSpec, "term_sizes", "Terminal sizes");
        addConfigGroup(ConfigSpec.serverSpec, "term_sizes.computer", "Computer");
        addConfigEntry(ConfigSpec.computerTermWidth, "Terminal width");
        addConfigEntry(ConfigSpec.computerTermHeight, "Terminal height");
        addConfigGroup(ConfigSpec.serverSpec, "term_sizes.pocket_computer", "Pocket Computer");
        addConfigEntry(ConfigSpec.pocketTermWidth, "Terminal width");
        addConfigEntry(ConfigSpec.pocketTermHeight, "Terminal height");
        addConfigGroup(ConfigSpec.serverSpec, "term_sizes.monitor", "Monitor");
        addConfigEntry(ConfigSpec.monitorWidth, "Max monitor width");
        addConfigEntry(ConfigSpec.monitorHeight, "Max monitor height");

        addConfigEntry(ConfigSpec.monitorRenderer, "Monitor renderer");
        addConfigEntry(ConfigSpec.monitorDistance, "Monitor distance");
        addConfigEntry(ConfigSpec.uploadNagDelay, "Upload nag delay");
        addConfigEntry(ConfigSpec.macosOptionAsAlt, "macOS: Option keys as Alt");
    }

    private Stream<String> getExpectedKeys(HolderLookup.Provider registries) {
        return Stream.of(
            BuiltInRegistries.BLOCK.holders()
                .filter(x -> x.key().location().getNamespace().equals(CCPolyglotAPI.MOD_ID))
                .map(x -> x.value().getDescriptionId())
                // Exclude blocks that just reuse vanilla translations, such as the lectern.
                .filter(x -> !x.startsWith("block.minecraft.")),
            BuiltInRegistries.ITEM.holders()
                .filter(x -> x.key().location().getNamespace().equals(CCPolyglotAPI.MOD_ID))
                .map(x -> x.value().getDescriptionId()),
            registries.lookupOrThrow(ITurtleUpgrade.REGISTRY).listElements().flatMap(x -> getTranslationKeys(x.value().getAdjective())),
            registries.lookupOrThrow(IPocketUpgrade.REGISTRY).listElements().flatMap(x -> getTranslationKeys(x.value().getAdjective())),
            Metric.metrics().values().stream().map(x -> AggregatedMetric.TRANSLATION_PREFIX + x.name() + ".name"),
            ConfigSpec.serverSpec.entries().map(ConfigFile.Entry::translationKey),
            ConfigSpec.clientSpec.entries().map(ConfigFile.Entry::translationKey),
            ComputerSelector.options().values().stream().map(ComputerSelector.Option::translationKey)
        ).flatMap(x -> x);
    }

    private static Stream<String> getTranslationKeys(Component component) {
        if (component.getContents() instanceof TranslatableContents contents) return Stream.of(contents.getKey());

        return component.getSiblings().stream().flatMap(LanguageProvider::getTranslationKeys);
    }

    private void add(String id, String text) {
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(text, "text cannot be null");

        if (translations.containsKey(id)) throw new IllegalArgumentException("Duplicate translation " + id);
        translations.put(id, text);
    }

    private void add(Item item, String text) {
        add(item.getDescriptionId(), text);
    }

    private void add(Metric metric, String text) {
        add(AggregatedMetric.TRANSLATION_PREFIX + metric.name() + ".name", text);
    }

    private void add(TagKey<Item> tag, String text) {
        add("tag.item." + tag.location().getNamespace() + "." + tag.location().getPath(), text);
    }

    private void addConfigGroup(ConfigFile spec, String path, String text) {
        var entry = spec.getEntry(path);
        if (!(entry instanceof ConfigFile.Group)) throw new IllegalArgumentException("Cannot find group " + path);
        addConfigEntry(entry, text);
    }

    private void addConfigEntry(ConfigFile.Entry value, String text) {
        add(value.translationKey(), text);
        add(value.translationKey() + ".tooltip", value.comment());
    }
}
