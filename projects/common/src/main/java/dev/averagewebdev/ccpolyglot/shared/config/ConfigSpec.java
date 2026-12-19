// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleToolDurability;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.Logging;
import dev.averagewebdev.ccpolyglot.core.apis.http.NetworkUtils;
import dev.averagewebdev.ccpolyglot.core.apis.http.options.ProxyType;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThreadConfig;
import dev.averagewebdev.ccpolyglot.shared.computer.core.TerminalSize;
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorRenderer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.filter.MarkerFilter;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class ConfigSpec {
    private static final int MODEM_MAX_RANGE = 100000;

    public static final ConfigFile serverSpec;

    public static final ConfigFile.Value<Integer> computerSpaceLimit;
    public static final ConfigFile.Value<Integer> floppySpaceLimit;
    public static final ConfigFile.Value<Integer> maximumFilesOpen;
    public static final ConfigFile.Value<String> defaultComputerSettings;
    public static final ConfigFile.Value<Boolean> logComputerErrors;
    public static final ConfigFile.Value<Boolean> logComputers;
    public static final ConfigFile.Value<Boolean> commandRequireCreative;
    public static final ConfigFile.Value<Boolean> itemComponents;
    public static final ConfigFile.Value<Integer> uploadMaxSize;
    public static final ConfigFile.Value<List<? extends String>> disabledGenericMethods;

    public static final ConfigFile.Value<Integer> computerThreads;
    public static final ConfigFile.Value<String> defaultOs;
    public static final ConfigFile.Value<Integer> maxMainGlobalTime;
    public static final ConfigFile.Value<Integer> maxMainComputerTime;
    public static final ConfigFile.Value<Integer> jsMaxStringLength;
    public static final ConfigFile.Value<Integer> jsMaxArrayBufferSize;
    public static final ConfigFile.Value<Integer> maxProcesses;
    public static final ConfigFile.Value<Integer> advancedConsoles;
    public static final ConfigFile.Value<Integer> scrollbackLines;
    public static final ConfigFile.Value<Integer> pipeCapacity;

    public static final ConfigFile.Value<Boolean> httpEnabled;
    public static final ConfigFile.Value<Boolean> httpWebsocketEnabled;
    public static final ConfigFile.Value<List<? extends UnmodifiableConfig>> httpRules;

    public static final ConfigFile.Value<Integer> httpMaxRequests;
    public static final ConfigFile.Value<Integer> httpMaxWebsockets;

    public static final ConfigFile.Value<Integer> httpDownloadBandwidth;
    public static final ConfigFile.Value<Integer> httpUploadBandwidth;

    public static final ConfigFile.Value<ProxyType> httpProxyType;
    public static final ConfigFile.Value<String> httpProxyHost;
    public static final ConfigFile.Value<Integer> httpProxyPort;

    public static final ConfigFile.Value<Boolean> commandBlockEnabled;
    public static final ConfigFile.Value<Integer> modemRange;
    public static final ConfigFile.Value<Integer> modemHighAltitudeRange;
    public static final ConfigFile.Value<Integer> modemRangeDuringStorm;
    public static final ConfigFile.Value<Integer> modemHighAltitudeRangeDuringStorm;
    public static final ConfigFile.Value<Integer> maxNotesPerTick;
    public static final ConfigFile.Value<Integer> monitorBandwidth;

    public static final ConfigFile.Value<Boolean> turtlesNeedFuel;
    public static final ConfigFile.Value<Integer> turtleEnergyCapacity;
    public static final ConfigFile.Value<Integer> advancedTurtleEnergyCapacity;
    public static final ConfigFile.Value<Integer> netheriteTurtleEnergyCapacity;
    public static final ConfigFile.Value<Integer> turtleEnergyPerMove;
    public static final ConfigFile.Value<Integer> advancedTurtleEnergyPerMove;
    public static final ConfigFile.Value<Integer> netheriteTurtleEnergyPerMove;
    public static final ConfigFile.Value<Integer> turtleMoveTicks;
    public static final ConfigFile.Value<Integer> advancedTurtleMoveTicks;
    public static final ConfigFile.Value<Integer> netheriteTurtleMoveTicks;
    public static final ConfigFile.Value<Integer> turtleTurnTicks;
    public static final ConfigFile.Value<Integer> advancedTurtleTurnTicks;
    public static final ConfigFile.Value<Integer> netheriteTurtleTurnTicks;
    public static final ConfigFile.Value<Integer> turtleActionTicks;
    public static final ConfigFile.Value<Integer> advancedTurtleActionTicks;
    public static final ConfigFile.Value<Integer> netheriteTurtleActionTicks;
    public static final ConfigFile.Value<Integer> turtleFuelToEnergyFactor;
    public static final ConfigFile.Value<Integer> turtleBurnRate;
    public static final ConfigFile.Value<Integer> advancedTurtleBurnRate;
    public static final ConfigFile.Value<Integer> netheriteTurtleBurnRate;
    public static final ConfigFile.Value<Integer> turtleMaxChargeRate;
    public static final ConfigFile.Value<Integer> turtleMaxDischargeRate;
    public static final ConfigFile.Value<Integer> advancedTurtleMaxChargeRate;
    public static final ConfigFile.Value<Integer> netheriteTurtleMaxChargeRate;
    public static final ConfigFile.Value<Integer> advancedTurtleMaxDischargeRate;
    public static final ConfigFile.Value<Integer> netheriteTurtleMaxDischargeRate;
    public static final ConfigFile.Value<Integer> turtleDefaultChargeRate;
    public static final ConfigFile.Value<Integer> turtleDefaultDischargeRate;
    public static final ConfigFile.Value<Integer> turtleMaxFluidFillRate;
    public static final ConfigFile.Value<Integer> turtleMaxFluidDrainRate;
    public static final ConfigFile.Value<Integer> turtleDefaultFluidFillRate;
    public static final ConfigFile.Value<Integer> turtleDefaultFluidDrainRate;
    public static final ConfigFile.Value<Boolean> turtlesCanPush;
    public static final ConfigFile.Value<TurtleToolDurability> turtleToolDurability;
    public static final ConfigFile.Value<Integer> turtleDigSpeed;
    public static final ConfigFile.Value<Integer> turtleToolCharge;

    public static final ConfigFile.Value<PlayerAccessLevel> pocketPlayerAccess;

    public static final ConfigFile.Value<Integer> computerTermWidth;
    public static final ConfigFile.Value<Integer> computerTermHeight;

    public static final ConfigFile.Value<Integer> pocketTermWidth;
    public static final ConfigFile.Value<Integer> pocketTermHeight;

    public static final ConfigFile.Value<Integer> monitorWidth;
    public static final ConfigFile.Value<Integer> monitorHeight;

    public static final ConfigFile clientSpec;

    public static final ConfigFile.Value<MonitorRenderer> monitorRenderer;
    public static final ConfigFile.Value<Integer> monitorDistance;
    public static final ConfigFile.Value<Integer> uploadNagDelay;
    public static final ConfigFile.Value<MacOptionAsAlt> macosOptionAsAlt;

    private static MarkerFilter logFilter = MarkerFilter.createFilter(Logging.COMPUTER_ERROR.getName(), Filter.Result.ACCEPT, Filter.Result.NEUTRAL);

    private ConfigSpec() {
    }

    static {
        if (LogManager.getContext(false) instanceof org.apache.logging.log4j.core.LoggerContext context) {
            context.addFilter(logFilter);
        }

        var builder = PlatformHelper.get().createConfigBuilder();

        { // General computers
            computerSpaceLimit = builder
                .comment("The disk space limit for computers and turtles, in bytes.")
                .define("computer_space_limit", 1000 * 1000);

            floppySpaceLimit = builder
                .comment("The disk space limit for floppy disks, in bytes.")
                .define("floppy_space_limit", 125 * 1000);

            uploadMaxSize = builder
                .comment("""
                    The file upload size limit, in bytes. Must be in range of 1 KiB and 16 MiB.
                    Keep in mind that uploads are processed in a single tick - large files or
                    poor network performance can stall the networking thread. And mind the disk space!""")
                .defineInRange("upload_max_size", Config.uploadMaxSize, 1024, 16 * 1024 * 1024);

            maximumFilesOpen = builder
                .comment("Set how many files a computer can have open at the same time. Set to 0 for unlimited.")
                .defineInRange("maximum_open_files", CoreConfig.maximumFilesOpen, 0, Integer.MAX_VALUE);

            defaultComputerSettings = builder
                .comment("""
                    A comma separated list of default settings (name=value) for new computers.
                    Not used yet: the ROM keeps its settings in /etc/<name>.json (the config module).""")
                .define("default_computer_settings", CoreConfig.defaultComputerSettings);

            logComputerErrors = builder
                .comment("""
                    Log exceptions thrown by peripherals and other script objects. This makes it easier
                    for mod authors to debug problems, but may result in log spam should people use
                    buggy methods.""")
                .define("log_computer_errors", true);

            logComputers = builder
                .comment("""
                    Make every computer write a log for debugging: the lines its consoles show, the
                    processes it starts and how they end, errors with their stack. The logs are plain
                    text in the world's cc_polyglot/logs folder (computer-<id>.log). /ccpolyglot log
                    switches the log of single computers on or off.""")
                .define("log_computers", Config.logComputers);

            commandRequireCreative = builder
                .comment("""
                    Require players to be in creative mode and be opped in order to interact with
                    command computers. This is the default behaviour for vanilla's Command blocks.""")
                .define("command_require_creative", Config.commandRequireCreative);

            itemComponents = builder
                .comment("""
                    Show the components of an item in its detailed information (getItemDetail with
                    detailed set, the equipped items of a turtle): the values that make it differ from
                    a plain item of its kind, such as a tool's mode or a mod's stored data. The item
                    component tag cc_polyglot:hidden_item_components lists the ones never shown.""")
                .define("item_components", Config.itemComponents);

            disabledGenericMethods = builder
                .comment("""
                    A list of generic methods or method sources to disable. Generic methods are
                    methods added to a block/block entity when there is no explicit peripheral
                    provider. This includes inventory methods (i.e. inventory.getItemDetail,
                    inventory.pushItems), and (if on Forge), the fluid_storage and energy_storage
                    methods.
                    Methods in this list can either be a whole group of methods (cc_polyglot:inventory)
                    or a single method (cc_polyglot:inventory#pushItems).
                    """)
                .worldRestart()
                .defineList("disabled_generic_methods", List.of(), () -> "", x -> x instanceof String);
        }

        {
            builder.comment("""
                Controls execution behaviour of computers. This is largely intended for
                fine-tuning servers, and generally shouldn't need to be touched.""");
            builder.push("execution");

            computerThreads = builder
                .comment("""
                    Set the number of threads computers can run on. A higher number means more
                    computers can run at once, but may induce lag. Please note that some mods may
                    not work with a thread count higher than 1. Use with caution.""")
                .worldRestart()
                .defineInRange("computer_threads", 1, 1, Integer.MAX_VALUE);

            defaultOs = builder
                .comment("""
                    The operating system computers boot unless they chose one ("os" in the world's
                    cc_polyglot/computers.json): "js", the JS OS, the only one so far. An unknown
                    name boots the JS OS.""")
                .define("default_os", CoreConfig.defaultOs);

            maxMainGlobalTime = builder
                .comment("""
                    The maximum time that can be spent executing tasks in a single tick, in
                    milliseconds.
                    Note, we will quite possibly go over this limit, as there's no way to tell how
                    long a will take - this aims to be the upper bound of the average time.""")
                .defineInRange("max_main_global_time", (int) TimeUnit.NANOSECONDS.toMillis(MainThreadConfig.DEFAULT_MAX_GLOBAL_TIME), 1, Integer.MAX_VALUE);

            maxMainComputerTime = builder
                .comment("""
                    The ideal maximum time a computer can execute for in a tick, in milliseconds.
                    Note, we will quite possibly go over this limit, as there's no way to tell how
                    long a will take - this aims to be the upper bound of the average time.""")
                .defineInRange("max_main_computer_time", (int) TimeUnit.NANOSECONDS.toMillis(MainThreadConfig.DEFAULT_MAX_COMPUTER_TIME), 1, Integer.MAX_VALUE);

            jsMaxStringLength = builder
                .comment("""
                    The maximum length (in UTF-16 code units) of a JavaScript string. Creating a
                    longer string (by concatenation, repeat, join, JSON.stringify, ...) throws a
                    catchable RangeError.""")
                .defineInRange("js_max_string_length", CoreConfig.jsMaxStringLength, 1024, Integer.MAX_VALUE);

            jsMaxArrayBufferSize = builder
                .comment("""
                    The maximum size in bytes of a JavaScript ArrayBuffer (including the buffers
                    behind typed arrays). Larger buffers throw a catchable RangeError.""")
                .defineInRange("js_max_array_buffer_size", CoreConfig.jsMaxArrayBufferSize, 1024, Integer.MAX_VALUE);

            maxProcesses = builder
                .comment("""
                    The maximum number of processes a computer running on GraalJS may run at once.
                    Starting another one fails with EAGAIN.""")
                .defineInRange("max_processes", CoreConfig.maxProcesses, 2, 4096);

            advancedConsoles = builder
                .comment("""
                    The number of virtual consoles on the screen of an advanced computer (switched
                    with Alt+1 ... Alt+9). Normal computers always have one.""")
                .defineInRange("advanced_consoles", CoreConfig.advancedConsoles, 1, 9);

            scrollbackLines = builder
                .comment("""
                    How many lines that scrolled off the top each virtual console keeps, to scroll
                    back to with Shift+PageUp or the mouse wheel. 0 turns the scrollback off.
                    Applies to consoles created after the change (the next boot).""")
                .defineInRange("scrollback_lines", CoreConfig.scrollbackLines, 0, 10000);

            pipeCapacity = builder
                .comment("""
                    How many characters a pipe between programs (or a virtual terminal's output)
                    buffers before its writer is held back. A pipe never holds more than four times
                    this; further writes are dropped.""")
                .defineInRange("pipe_capacity", CoreConfig.pipeCapacity, 1024, 16 * 1024 * 1024);

            builder.pop();
        }

        { // HTTP
            builder.comment("Controls the HTTP API");
            builder.push("http");

            httpEnabled = builder
                .comment("""
                    Enable the "http" API on Computers. Disabling this also disables the "pastebin" and
                    "wget" programs, that many users rely on. It's recommended to leave this on and use
                    the "rules" config option to impose more fine-grained control.""")
                .define("enabled", CoreConfig.httpEnabled);

            httpWebsocketEnabled = builder
                .comment("Enable use of http websockets. This requires the \"http_enable\" option to also be true.")
                .define("websocket_enabled", CoreConfig.httpWebsocketEnabled);

            httpRules = builder
                .comment("""
                    A list of rules which control behaviour of the "http" API for specific domains or
                    IPs. Each rule matches against a hostname and an optional port, and then sets several
                    properties for the request.  Rules are evaluated in order, meaning earlier rules override
                    later ones.

                    Valid properties:
                     - "host" (required): The domain or IP address this rule matches. This may be a domain name
                       ("pastebin.com"), wildcard ("*.pastebin.com") or CIDR notation ("127.0.0.0/8").
                     - "port" (optional): Only match requests for a specific port, such as 80 or 443.

                     - "action" (optional): Whether to allow or deny this request.
                     - "max_download" (optional): The maximum size (in bytes) that a computer can download in this
                       request.
                     - "max_upload" (optional): The maximum size (in bytes) that a computer can upload in a this request.
                     - "max_websocket_message" (optional): The maximum size (in bytes) that a computer can send or
                       receive in one websocket packet.
                     - "use_proxy" (optional): Enable use of the HTTP/SOCKS proxy if it is configured.""")
                .defineList("rules", AddressRuleConfig.defaultRules(), AddressRuleConfig::newRule, x -> x instanceof UnmodifiableConfig);

            httpMaxRequests = builder
                .comment("""
                    The number of http requests a computer can make at one time. Additional requests
                    will be queued, and sent when the running requests have finished. Set to 0 for
                    unlimited.""")
                .defineInRange("max_requests", CoreConfig.httpMaxRequests, 0, Integer.MAX_VALUE);

            httpMaxWebsockets = builder
                .comment("The number of websockets a computer can have open at one time.")
                .defineInRange("max_websockets", CoreConfig.httpMaxWebsockets, 1, Integer.MAX_VALUE);

            builder
                .comment("Limits bandwidth used by computers.")
                .push("bandwidth");

            httpDownloadBandwidth = builder
                .comment("The number of bytes which can be downloaded in a second. This is shared across all computers. (bytes/s).")
                .defineInRange("global_download", CoreConfig.httpDownloadBandwidth, 1, Integer.MAX_VALUE);

            httpUploadBandwidth = builder
                .comment("The number of bytes which can be uploaded in a second. This is shared across all computers. (bytes/s).")
                .defineInRange("global_upload", CoreConfig.httpUploadBandwidth, 1, Integer.MAX_VALUE);

            builder.pop();

            builder
                .comment("""
                    Tunnels HTTP and websocket requests through a proxy server. Only affects HTTP
                    rules with "use_proxy" set to true (off by default).
                    If authentication is required for the proxy, create a "cc_polyglot-proxy.pw"
                    file in the same directory as "cc_polyglot-server.toml", containing the
                    username and password separated by a colon, e.g. "myuser:mypassword". For
                    SOCKS4 proxies only the username is required.""")
                .push("proxy");

            httpProxyType = builder
                .comment("The type of proxy to use.")
                .defineEnum("type", CoreConfig.httpProxyType);

            httpProxyHost = builder
                .comment("The hostname or IP address of the proxy server.")
                .define("host", CoreConfig.httpProxyHost);

            httpProxyPort = builder
                .comment("The port of the proxy server.")
                .defineInRange("port", CoreConfig.httpProxyPort, 1, 65536);

            builder.pop();

            builder.pop();
        }

        { // Peripherals
            builder.comment("Various options relating to peripherals.");
            builder.push("peripheral");

            commandBlockEnabled = builder
                .comment("Enable Command Block peripheral support")
                .define("command_block_enabled", Config.enableCommandBlock);

            modemRange = builder
                .comment("The range of Wireless Modems at low altitude in clear weather, in meters.")
                .defineInRange("modem_range", Config.modemRange, 0, MODEM_MAX_RANGE);

            modemHighAltitudeRange = builder
                .comment("The range of Wireless Modems at maximum altitude in clear weather, in meters.")
                .defineInRange("modem_high_altitude_range", Config.modemHighAltitudeRange, 0, MODEM_MAX_RANGE);

            modemRangeDuringStorm = builder
                .comment("The range of Wireless Modems at low altitude in stormy weather, in meters.")
                .defineInRange("modem_range_during_storm", Config.modemRangeDuringStorm, 0, MODEM_MAX_RANGE);

            modemHighAltitudeRangeDuringStorm = builder
                .comment("The range of Wireless Modems at maximum altitude in stormy weather, in meters.")
                .defineInRange("modem_high_altitude_range_during_storm", Config.modemHighAltitudeRangeDuringStorm, 0, MODEM_MAX_RANGE);

            maxNotesPerTick = builder
                .comment("Maximum amount of notes a speaker can play at once.")
                .defineInRange("max_notes_per_tick", Config.maxNotesPerTick, 1, Integer.MAX_VALUE);

            monitorBandwidth = builder
                .comment("""
                    The limit to how much monitor data can be sent *per tick*. Note:
                     - Bandwidth is measured before compression, so the data sent to the client is
                       smaller.
                     - This ignores the number of players a packet is sent to. Updating a monitor for
                       one player consumes the same bandwidth limit as sending to 20.
                     - A full sized monitor sends ~25kb of data. So the default (1MB) allows for ~40
                       monitors to be updated in a single tick.
                    Set to 0 to disable.""")
                .defineInRange("monitor_bandwidth", (int) Config.monitorBandwidth, 0, Integer.MAX_VALUE);

            builder.pop();
        }

        { // Turtles
            builder.comment("""
                Various options relating to turtles. The energy values are defaults chosen against other mods'
                machines (#118); servers may change every one of them.""");
            builder.push("turtle");

            turtlesNeedFuel = builder
                .comment("Set whether Turtles require fuel to move.")
                .define("need_fuel", Config.turtlesNeedFuel);

            turtleEnergyCapacity = builder
                .comment("""
                    The Forge Energy (FE) storage capacity for Turtles. The default holds as much as an AE2 energy
                    cell: 20,000 moves at the default cost, CC: Tweaked's fuel limit.""")
                .defineInRange("normal_energy_capacity", Config.turtleEnergyCapacity, 0, Integer.MAX_VALUE);

            advancedTurtleEnergyCapacity = builder
                .comment("""
                    The Forge Energy (FE) storage capacity for Advanced Turtles. The default holds as much as a Flux
                    Storage or a Create Crafts & Additions accumulator: 100,000 moves at the default cost.""")
                .defineInRange("advanced_energy_capacity", Config.advancedTurtleEnergyCapacity, 0, Integer.MAX_VALUE);

            netheriteTurtleEnergyCapacity = builder
                .comment("""
                    The same as advanced_energy_capacity for a netherite turtle: 500,000 moves at the default cost.
                    Provisional (#97 P3): the netherite defaults are to be reviewed.""")
                .defineInRange("netherite_energy_capacity", Config.netheriteTurtleEnergyCapacity, 0, Integer.MAX_VALUE);

            turtleEnergyPerMove = builder
                .comment("""
                    The Forge Energy (FE) a normal turtle consumes per move, before its upgrades. The default (20 FE,
                    what a basic Mekanism or Thermal machine draws in a tick) keeps CC: Tweaked's number of moves per
                    full turtle.""")
                .defineInRange("normal_energy_per_move", Config.turtleEnergyPerMove, 0, Integer.MAX_VALUE);

            advancedTurtleEnergyPerMove = builder
                .comment("The same as normal_energy_per_move for an advanced turtle.")
                .defineInRange("advanced_energy_per_move", Config.advancedTurtleEnergyPerMove, 0, Integer.MAX_VALUE);

            netheriteTurtleEnergyPerMove = builder
                .comment("""
                    The same as normal_energy_per_move for a netherite turtle. Provisional (#97 P3): the netherite
                    defaults are to be reviewed.""")
                .defineInRange("netherite_energy_per_move", Config.netheriteTurtleEnergyPerMove, 0, Integer.MAX_VALUE);

            turtleMoveTicks = builder
                .comment("How many ticks a normal turtle takes for a move, before its upgrades.")
                .defineInRange("normal_move_ticks", Config.turtleMoveTicks, 1, 1200);

            advancedTurtleMoveTicks = builder
                .comment("The same as normal_move_ticks for an advanced turtle.")
                .defineInRange("advanced_move_ticks", Config.advancedTurtleMoveTicks, 1, 1200);

            netheriteTurtleMoveTicks = builder
                .comment("""
                    The same as normal_move_ticks for a netherite turtle. Provisional (#97 P3): the netherite defaults
                    are to be reviewed.""")
                .defineInRange("netherite_move_ticks", Config.netheriteTurtleMoveTicks, 1, 1200);

            turtleTurnTicks = builder
                .comment("How many ticks a normal turtle takes to turn, before its upgrades.")
                .defineInRange("normal_turn_ticks", Config.turtleTurnTicks, 1, 1200);

            advancedTurtleTurnTicks = builder
                .comment("The same as normal_turn_ticks for an advanced turtle.")
                .defineInRange("advanced_turn_ticks", Config.advancedTurtleTurnTicks, 1, 1200);

            netheriteTurtleTurnTicks = builder
                .comment("""
                    The same as normal_turn_ticks for a netherite turtle. Provisional (#97 P3): the netherite defaults
                    are to be reviewed.""")
                .defineInRange("netherite_turn_ticks", Config.netheriteTurtleTurnTicks, 1, 1200);

            turtleActionTicks = builder
                .comment("""
                    How many ticks any other action of a normal turtle takes (placing, attacking, a tool's swing, a
                    wait), before its upgrades. Digging takes its own time (dig_speed).""")
                .defineInRange("normal_action_ticks", Config.turtleActionTicks, 1, 1200);

            advancedTurtleActionTicks = builder
                .comment("The same as normal_action_ticks for an advanced turtle.")
                .defineInRange("advanced_action_ticks", Config.advancedTurtleActionTicks, 1, 1200);

            netheriteTurtleActionTicks = builder
                .comment("""
                    The same as normal_action_ticks for a netherite turtle. Provisional (#97 P3): the netherite defaults
                    are to be reviewed.""")
                .defineInRange("netherite_action_ticks", Config.netheriteTurtleActionTicks, 1, 1200);

            turtleFuelToEnergyFactor = builder
                .comment("""
                    The Forge Energy (FE) produced per tick of an item's burn time when it burns in the turtle's
                    burner (FE = burnTime * factor). Independent of the per-movement cost. Burning fuel in a turtle is meant
                    as an emergency generator: the default gives a third of what a generator makes of it (coal:
                    1600 * 5 = 8,000 FE, 400 moves; Thermal's Stirling Dynamo makes 24,000 FE), so charging the
                    turtle from a generator pays off.""")
                .defineInRange("fuel_to_energy_factor", Config.turtleFuelToEnergyFactor, 0, Integer.MAX_VALUE);

            turtleBurnRate = builder
                .comment("""
                    The Forge Energy (FE/t) a normal turtle's burner gives while an item burns: its energy comes in
                    over time, not at once. The default is ten times a furnace's speed (coal: 8,000 FE in 160 ticks).""")
                .defineInRange("normal_burn_rate", Config.turtleBurnRate, 1, Integer.MAX_VALUE);

            advancedTurtleBurnRate = builder
                .comment("""
                    The same as normal_burn_rate for an advanced turtle. The default is twenty times a furnace's speed
                    (coal in 80 ticks).""")
                .defineInRange("advanced_burn_rate", Config.advancedTurtleBurnRate, 1, Integer.MAX_VALUE);

            netheriteTurtleBurnRate = builder
                .comment("""
                    The same as normal_burn_rate for a netherite turtle. The default is forty times a furnace's speed
                    (coal in 40 ticks). Provisional (#97 P3): the netherite defaults are to be reviewed.""")
                .defineInRange("netherite_burn_rate", Config.netheriteTurtleBurnRate, 1, Integer.MAX_VALUE);

            turtleMaxChargeRate = builder
                .comment("""
                    The most Forge Energy (FE/t) a normal turtle's own store takes in: from its neighbours (capping
                    each per-side charge rate), with each turtle.absorbEnergy call, and as an item in a charger.
                    Equipped batteries add their own rates; one that shows none counts with this. The default fills an
                    empty turtle in about 10 seconds.""")
                .defineInRange("normal_max_charge_rate", Config.turtleMaxChargeRate, 0, Integer.MAX_VALUE);

            turtleMaxDischargeRate = builder
                .comment("""
                    The most Forge Energy (FE/t) a normal turtle's own store gives out: to its neighbours (capping each
                    per-side discharge rate), with each turtle.transferEnergy call, and as an item. Equipped batteries
                    add their own rates; one that shows none counts with this. The default matches
                    normal_max_charge_rate.""")
                .defineInRange("normal_max_discharge_rate", Config.turtleMaxDischargeRate, 0, Integer.MAX_VALUE);

            advancedTurtleMaxChargeRate = builder
                .comment("""
                    The same as normal_max_charge_rate for an advanced turtle. The default fills an empty one in about
                    10 seconds.""")
                .defineInRange("advanced_max_charge_rate", Config.advancedTurtleMaxChargeRate, 0, Integer.MAX_VALUE);

            netheriteTurtleMaxChargeRate = builder
                .comment("""
                    The same as normal_max_charge_rate for a netherite turtle. The default fills an empty one in about
                    10 seconds. Provisional (#97 P3): the netherite defaults are to be reviewed.""")
                .defineInRange("netherite_max_charge_rate", Config.netheriteTurtleMaxChargeRate, 0, Integer.MAX_VALUE);

            advancedTurtleMaxDischargeRate = builder
                .comment("""
                    The same as normal_max_discharge_rate for an advanced turtle. The default matches
                    advanced_max_charge_rate.""")
                .defineInRange("advanced_max_discharge_rate", Config.advancedTurtleMaxDischargeRate, 0, Integer.MAX_VALUE);

            netheriteTurtleMaxDischargeRate = builder
                .comment("""
                    The same as normal_max_discharge_rate for a netherite turtle. The default matches
                    netherite_max_charge_rate. Provisional (#97 P3): the netherite defaults are to be reviewed.""")
                .defineInRange("netherite_max_discharge_rate", Config.netheriteTurtleMaxDischargeRate, 0, Integer.MAX_VALUE);

            turtleDefaultChargeRate = builder
                .comment("""
                    The charge rate (FE/t) a new turtle has on every side, until a script changes it with
                    turtle.setChargeRate. The default (the largest number) charges as fast as the turtle's maximum allows;
                    0 makes a turtle charge only where a script allows it. Turtles keep their rates, so a change applies
                    to turtles placed afterwards.""")
                .defineInRange("default_charge_rate", Config.turtleDefaultChargeRate, 0, Integer.MAX_VALUE);

            turtleDefaultDischargeRate = builder
                .comment("""
                    The discharge rate (FE/t) a new turtle has on every side, until a script changes it with
                    turtle.setDischargeRate. The default 0 gives energy to no neighbour on its own. Turtles keep their
                    rates, so a change applies to turtles placed afterwards.""")
                .defineInRange("default_discharge_rate", Config.turtleDefaultDischargeRate, 0, Integer.MAX_VALUE);

            turtleMaxFluidFillRate = builder
                .comment("""
                    The most fluid (mB/t) a block next to a turtle may put into one of its equipped tanks, capping each
                    tank's per-side fill rate and each absorbFluid call. The default is a bucket a tick.""")
                .defineInRange("max_fluid_fill_rate", Config.turtleMaxFluidFillRate, 0, Integer.MAX_VALUE);

            turtleMaxFluidDrainRate = builder
                .comment("""
                    The most fluid (mB/t) a block next to a turtle may take out of one of its equipped tanks, capping
                    each tank's per-side drain rate and each transferFluid call. The default is a bucket a tick.""")
                .defineInRange("max_fluid_drain_rate", Config.turtleMaxFluidDrainRate, 0, Integer.MAX_VALUE);

            turtleDefaultFluidFillRate = builder
                .comment("""
                    The fill rate (mB/t) an equipped tank has on every side of the turtle until a script changes it.
                    The default (the largest number) takes fluid in as fast as max_fluid_fill_rate allows. A tank
                    starts with the defaults again whenever it is equipped.""")
                .defineInRange("default_fluid_fill_rate", Config.turtleDefaultFluidFillRate, 0, Integer.MAX_VALUE);

            turtleDefaultFluidDrainRate = builder
                .comment("""
                    The drain rate (mB/t) an equipped tank has on every side of the turtle until a script changes it.
                    The default 0 lets no neighbour take fluid out.""")
                .defineInRange("default_fluid_drain_rate", Config.turtleDefaultFluidDrainRate, 0, Integer.MAX_VALUE);

            turtlesCanPush = builder
                .comment("""
                    If set to true, Turtles will push entities out of the way instead of stopping if
                    there is space to do so.""")
                .define("can_push", Config.turtlesCanPush);

            turtleToolDurability = builder
                .comment("""
                    When tools equipped on turtles (pickaxes, swords, ...) lose durability: "never", "when_enchanted"
                    (only enchanted tools, the default) or "always". Digging and attacking then wear the tool as they would in a
                    player's hand, and a tool that breaks is removed from the turtle. A tool upgrade's own
                    "consumeDurability" (datapack) takes precedence over this default.""")
                .defineEnum("tool_durability", Config.turtleToolDurability);

            turtleDigSpeed = builder
                .comment("""
                    How fast turtles dig, in percent. A turtle breaks a block as a player would with the same tool,
                    but 4/3 as fast (in 3/4 of the player's time, at least one tick): 200 digs twice as fast, 50 half
                    as fast, and 0 breaks every block at once.""")
                .defineInRange("dig_speed", Config.turtleDigSpeed, 0, 10000);

            turtleToolCharge = builder
                .comment("""
                    Up to how much energy (FE) a turtle charges a tool that holds energy (another mod's drill) from its
                    own energy, before it digs, attacks or uses it and on every tick of a dig: to the tool's capacity
                    or this, whichever is less. 0 never charges.""")
                .defineInRange("tool_charge", Config.turtleToolCharge, 0, Integer.MAX_VALUE);

            builder.pop();
        }

        {
            builder.comment("Options for pocket computers.").push("pocket");

            pocketPlayerAccess = builder
                .comment("""
                    How far a pocket computer reaches into the player carrying it: "off" (nothing: the player
                    module and the charger upgrade fail), "read_only" (programs read the player's items, state and
                    target, the charger charges and discharges their items; nothing is moved or used) or "full" (the
                    default: with the player upgrade, programs also move, drop and use the player's items).""")
                .defineEnum("player_access", Config.pocketPlayerAccess);

            builder.pop();
        }

        {
            builder
                .comment("""
                    Configure the size of various computer's terminals.
                    Larger terminals require more bandwidth, so use with care.""")
                .push("term_sizes");

            builder.comment("Terminal size of computers.").push("computer");
            computerTermWidth = builder.comment("Width of computer terminal").defineInRange("width", Config.DEFAULT_COMPUTER_TERM_WIDTH, 1, TerminalSize.MAX_SIZE);
            computerTermHeight = builder.comment("Height of computer terminal").defineInRange("height", Config.DEFAULT_COMPUTER_TERM_HEIGHT, 1, TerminalSize.MAX_SIZE);
            builder.pop();

            builder.comment("Terminal size of pocket computers.").push("pocket_computer");
            pocketTermWidth = builder.comment("Width of pocket computer terminal").defineInRange("width", Config.DEFAULT_POCKET_TERM_WIDTH, 1, TerminalSize.MAX_SIZE);
            pocketTermHeight = builder.comment("Height of pocket computer terminal").defineInRange("height", Config.DEFAULT_POCKET_TERM_HEIGHT, 1, TerminalSize.MAX_SIZE);
            builder.pop();

            builder.comment("Maximum size of monitors (in blocks).").push("monitor");
            monitorWidth = builder.comment("Maximum width of monitors").defineInRange("width", Config.monitorWidth, 1, 32);
            monitorHeight = builder.comment("Maximum height of monitors").defineInRange("height", Config.monitorHeight, 1, 32);
            builder.pop();

            builder.pop();
        }

        serverSpec = builder.build(ConfigSpec::syncServer);

        var clientBuilder = PlatformHelper.get().createConfigBuilder();
        monitorRenderer = clientBuilder
            .comment("""
                The renderer to use for monitors. Generally this should be kept at "best" - if
                monitors have performance issues, you may wish to experiment with alternative
                renderers.""")
            .defineEnum("monitor_renderer", MonitorRenderer.BEST);
        monitorDistance = clientBuilder
            .comment("""
                The maximum distance monitors will render at. This defaults to the standard tile
                entity limit, but may be extended if you wish to build larger monitors.""")
            .defineInRange("monitor_distance", 64, 16, 1024);
        uploadNagDelay = clientBuilder
            .comment("The delay in seconds after which we'll notify about unhandled imports. Set to 0 to disable.")
            .defineInRange("upload_nag_delay", Config.uploadNagDelay, 0, 60);
        macosOptionAsAlt = clientBuilder
            .comment("""
                macOS only: which Option keys are Alt on a computer ("none", "left", "right" or "both").
                macOS types a character for every Option+key (Option+L = @ on German keyboards), so
                with "none" Alt shortcuts such as Alt+B in the shell do not exist. An Option key used
                as Alt types the key's own character instead, with Alt.""")
            .defineEnum("macos_option_as_alt", Config.macosOptionAsAlt);

        clientSpec = clientBuilder.build(ConfigSpec::syncClient);
    }

    public static void syncServer(@Nullable Path path) {
        // General
        Config.uploadMaxSize = uploadMaxSize.get();
        CoreConfig.maximumFilesOpen = maximumFilesOpen.get();
        CoreConfig.defaultComputerSettings = defaultComputerSettings.get();
        CoreConfig.defaultOs = defaultOs.get();
        Config.commandRequireCreative = commandRequireCreative.get();
        Config.logComputers = logComputers.get();
        Config.itemComponents = itemComponents.get();

        // Execution. The stack depth is read when a computer's JS context is created, so it applies on the next boot.
        CoreConfig.jsMaxStringLength = jsMaxStringLength.get();
        CoreConfig.jsMaxArrayBufferSize = jsMaxArrayBufferSize.get();
        CoreConfig.advancedConsoles = advancedConsoles.get();
        CoreConfig.scrollbackLines = scrollbackLines.get();
        CoreConfig.maxProcesses = maxProcesses.get();
        CoreConfig.pipeCapacity = pipeCapacity.get();

        // Update our log filter if needed.
        var logFilter = MarkerFilter.createFilter(
            Logging.COMPUTER_ERROR.getName(),
            logComputerErrors.get() ? Filter.Result.ACCEPT : Filter.Result.DENY,
            Filter.Result.NEUTRAL
        );
        if (!logFilter.equals(ConfigSpec.logFilter) && LogManager.getContext(false) instanceof org.apache.logging.log4j.core.LoggerContext context) {
            context.removeFilter(ConfigSpec.logFilter);
            context.addFilter(ConfigSpec.logFilter = logFilter);
        }

        // HTTP
        CoreConfig.httpEnabled = httpEnabled.get();
        CoreConfig.httpWebsocketEnabled = httpWebsocketEnabled.get();

        CoreConfig.httpRules = httpRules.get().stream().map(AddressRuleConfig::parseRule).toList();

        CoreConfig.httpMaxRequests = httpMaxRequests.get();
        CoreConfig.httpMaxWebsockets = httpMaxWebsockets.get();
        CoreConfig.httpDownloadBandwidth = httpDownloadBandwidth.get();
        CoreConfig.httpUploadBandwidth = httpUploadBandwidth.get();

        CoreConfig.httpProxyType = httpProxyType.get();
        CoreConfig.httpProxyHost = httpProxyHost.get();
        CoreConfig.httpProxyPort = httpProxyPort.get();

        if (path != null) ProxyPasswordConfig.init(path.resolveSibling(CCPolyglotAPI.MOD_ID + "-proxy.pw"));

        NetworkUtils.reloadConfig();

        // Peripheral
        Config.enableCommandBlock = commandBlockEnabled.get();
        Config.maxNotesPerTick = maxNotesPerTick.get();
        Config.modemRange = modemRange.get();
        Config.modemHighAltitudeRange = modemHighAltitudeRange.get();
        Config.modemRangeDuringStorm = modemRangeDuringStorm.get();
        Config.modemHighAltitudeRangeDuringStorm = modemHighAltitudeRangeDuringStorm.get();
        Config.monitorBandwidth = monitorBandwidth.get();

        // Turtles
        Config.turtlesNeedFuel = turtlesNeedFuel.get();
        Config.turtleEnergyCapacity = turtleEnergyCapacity.get();
        Config.advancedTurtleEnergyCapacity = advancedTurtleEnergyCapacity.get();
        Config.netheriteTurtleEnergyCapacity = netheriteTurtleEnergyCapacity.get();
        Config.turtleEnergyPerMove = turtleEnergyPerMove.get();
        Config.advancedTurtleEnergyPerMove = advancedTurtleEnergyPerMove.get();
        Config.netheriteTurtleEnergyPerMove = netheriteTurtleEnergyPerMove.get();
        Config.turtleMoveTicks = turtleMoveTicks.get();
        Config.advancedTurtleMoveTicks = advancedTurtleMoveTicks.get();
        Config.netheriteTurtleMoveTicks = netheriteTurtleMoveTicks.get();
        Config.turtleTurnTicks = turtleTurnTicks.get();
        Config.advancedTurtleTurnTicks = advancedTurtleTurnTicks.get();
        Config.netheriteTurtleTurnTicks = netheriteTurtleTurnTicks.get();
        Config.turtleActionTicks = turtleActionTicks.get();
        Config.advancedTurtleActionTicks = advancedTurtleActionTicks.get();
        Config.netheriteTurtleActionTicks = netheriteTurtleActionTicks.get();
        Config.turtleFuelToEnergyFactor = turtleFuelToEnergyFactor.get();
        Config.turtleBurnRate = turtleBurnRate.get();
        Config.advancedTurtleBurnRate = advancedTurtleBurnRate.get();
        Config.netheriteTurtleBurnRate = netheriteTurtleBurnRate.get();
        Config.turtleMaxChargeRate = turtleMaxChargeRate.get();
        Config.turtleMaxDischargeRate = turtleMaxDischargeRate.get();
        Config.advancedTurtleMaxChargeRate = advancedTurtleMaxChargeRate.get();
        Config.netheriteTurtleMaxChargeRate = netheriteTurtleMaxChargeRate.get();
        Config.advancedTurtleMaxDischargeRate = advancedTurtleMaxDischargeRate.get();
        Config.netheriteTurtleMaxDischargeRate = netheriteTurtleMaxDischargeRate.get();
        Config.turtleDefaultChargeRate = turtleDefaultChargeRate.get();
        Config.turtleDefaultDischargeRate = turtleDefaultDischargeRate.get();
        Config.turtleMaxFluidFillRate = turtleMaxFluidFillRate.get();
        Config.turtleMaxFluidDrainRate = turtleMaxFluidDrainRate.get();
        Config.turtleDefaultFluidFillRate = turtleDefaultFluidFillRate.get();
        Config.turtleDefaultFluidDrainRate = turtleDefaultFluidDrainRate.get();
        Config.turtlesCanPush = turtlesCanPush.get();
        Config.turtleToolDurability = turtleToolDurability.get();
        Config.turtleDigSpeed = turtleDigSpeed.get();
        Config.turtleToolCharge = turtleToolCharge.get();
        Config.pocketPlayerAccess = pocketPlayerAccess.get();

        // Terminal size
        Config.monitorWidth = monitorWidth.get();
        Config.monitorHeight = monitorHeight.get();
    }

    public static void syncClient(@Nullable Path path) {
        Config.monitorRenderer = monitorRenderer.get();
        Config.monitorDistance = monitorDistance.get();
        Config.uploadNagDelay = uploadNagDelay.get();
        Config.macosOptionAsAlt = macosOptionAsAlt.get();
    }
}
