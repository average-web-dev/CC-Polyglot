// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IDynamicPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Optional;

/**
 * The device registry of {@code internal/peripheral} (#61): devices on the sides and devices attached by another
 * peripheral ({@link IComputerAccess#attachDevice}, as a wired modem does) are the same, by id.
 */
public class PeripheralAPITest {
    @Test
    void devicesById() {
        ComputerBootstrap.run(
            """
                var peripheral = requireInternal('internal/peripheral');
                var events = require('system');
                var system = require('system');
                function same(a, b, message) { assert(JSON.stringify(a) === JSON.stringify(b), message + ': ' + JSON.stringify(a)); }

                // Sides get <type>_<side> outside a world; the hub's device has the id the hub gave it.
                same(peripheral.getNames(), ['hub_top', 'thing_7', 'thing_left'], 'every device, sorted');
                same(peripheral.getType('thing_7'), ['thing'], 'types by id');
                assert(peripheral.hasType('thing_7', 'thing') === true, 'hasType');
                assert(peripheral.getType('thing_8') === null, 'no such device');
                assert(peripheral.getDeviceOn('top') === 'hub_top', 'the device on a side');
                assert(peripheral.getDeviceOn('bottom') === null, 'nothing on the bottom');
                assert(peripheral.isPresent('left') === true, 'a side still finds its device');
                assert(peripheral.call('thing_7', 'which') === 'hub', 'calls by id');
                assert(peripheral.call('thing_7', 'name') === 'thing_7', 'the attachment name is the id');
                assert(peripheral.call('left', 'name') === 'thing_left', 'also for a device on a side');

                // The same device reached twice is one device: the first attachment stays in use.
                var seen = [];
                events.on('peripheral', function (id) { seen.push('+' + id); });
                events.on('peripheral_detach', function (id) { seen.push('-' + id); });
                peripheral.call('top', 'attachCopy');
                same(peripheral.getNames(), ['hub_top', 'thing_7', 'thing_left'], 'no second entry');
                assert(peripheral.call('thing_left', 'which') === 'left', 'the first attachment is used');
                peripheral.call('top', 'detachCopy');
                assert(peripheral.isPresent('thing_left'), 'still there');

                peripheral.call('top', 'detach7');
                assert(peripheral.isPresent('thing_7') === false, 'detached');
                await require('system/promises').sleep(1);
                same(seen, ['-thing_7'], 'events by id, none for the copy');

                var err = null;
                try { peripheral.call('thing_7', 'which'); } catch (e) { err = String(e.message); }
                assert(err === 'No such device: thing_7', 'error: ' + err);
                export {};""",
            x -> {
                x.getEnvironment().setPeripheral(ComputerSide.TOP, new Hub());
                x.getEnvironment().setPeripheral(ComputerSide.LEFT, new Thing("left"));
            },
            50);
    }

    /**
     * A device method's arguments are declared and checked like any native function's (#82): argument errors are
     * Node's, name the device method and describe the value it was given, also from the main thread and in the
     * promise form. A dynamic peripheral's hand-parsed errors name the method too.
     */
    @Test
    void argumentErrors() {
        ComputerBootstrap.run(
            """
                var peripheral = requireInternal('internal/peripheral');
                var promised = requireInternal('internal/peripheral/promises');
                function describe(e) { return e.name + '|' + e.code + '|' + e.message; }
                function thrown(f) { try { f(); } catch (e) { return describe(e); } return 'nothing thrown'; }
                function same(actual, expected) { assert(actual === expected, actual); }

                same(thrown(() => peripheral.call('gauge_top', 'label', 5)),
                    'TypeError|ERR_INVALID_ARG_TYPE|The "text" argument must be of type string. Received type number (5)');
                same(thrown(() => peripheral.call('gauge_top', 'setScale', 9)),
                    'RangeError|ERR_OUT_OF_RANGE|The value of "scale" is out of range. It must be >= 0.5 && <= 5. Received 9');
                same(thrown(() => peripheral.call('gauge_top', 'pick', true)),
                    'TypeError|ERR_INVALID_ARG_TYPE|The "slot" argument must be one of type number or string. Received type boolean (true)');
                same(peripheral.call('gauge_top', 'pick', 'top'), 'top');
                same(peripheral.call('gauge_top', 'pick', 3), 'slot 3');
                same(thrown(() => peripheral.call('gauge_top', 'slot', 17)),
                    'RangeError|ERR_OUT_OF_RANGE|The value of "slot" is out of range. It must be >= 1 && <= 16. Received 17');
                same(peripheral.call('gauge_top', 'slot', 4), 4);
                same(await promised.call('gauge_top', 'slot', 0).then(() => 'resolved', describe),
                    'RangeError|ERR_OUT_OF_RANGE|The value of "slot" is out of range. It must be >= 1 && <= 16. Received 0');
                same(await promised.call('gauge_top', 'label', null).then(() => 'resolved', describe),
                    'TypeError|ERR_INVALID_ARG_TYPE|The "text" argument must be of type string. Received null');
                same(thrown(() => peripheral.call('gauge_top', 'wait', NaN)),
                    'RangeError|ERR_OUT_OF_RANGE|The value of "seconds" is out of range. It must be a finite number. Received NaN');
                same(thrown(() => peripheral.call('gauge_top', 'setScale', Infinity)),
                    'RangeError|ERR_OUT_OF_RANGE|The value of "scale" is out of range. It must be >= 0.5 && <= 5. Received Infinity');
                same(thrown(() => peripheral.call('dial_left', 'turn', 'x')),
                    "TypeError|ERR_INVALID_ARG_TYPE|bad argument #1 to 'turn' (number expected, got string)");
                export {};""",
            x -> {
                x.getEnvironment().setPeripheral(ComputerSide.TOP, new Gauge());
                x.getEnvironment().setPeripheral(ComputerSide.LEFT, new Dial());
            },
            50);
    }

    public static class Gauge implements IPeripheral {
        @ScriptFunction
        public final String label(String text) {
            return text;
        }

        @ScriptFunction
        public final double setScale(@Range(min = 0.5, max = 5) double scale) {
            return scale;
        }

        @ScriptFunction
        public final String pick(String slot) {
            return slot;
        }

        @ScriptFunction("pick")
        public final String pickSlot(int slot) {
            return "slot " + slot;
        }

        @ScriptFunction(mainThread = true)
        public final int slot(@Range(min = 1, max = 16) int slot) {
            return slot;
        }

        @ScriptFunction
        public final double wait(@Range Optional<Double> seconds) {
            return seconds.orElse(0.0);
        }

        @Override
        public String getType() {
            return "gauge";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }

    /** Reads its arguments by hand, as an addon's dynamic peripheral may. */
    public static class Dial implements IDynamicPeripheral {
        @Override
        public String[] getMethodNames() {
            return new String[]{ "turn" };
        }

        @Override
        public MethodResult callMethod(IComputerAccess computer, IContext context, int method, IArguments arguments) throws ScriptException {
            return MethodResult.of(arguments.getDouble(0));
        }

        @Override
        public String getType() {
            return "dial";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }

    public static class Thing implements IPeripheral {
        private final String which;

        public Thing(String which) {
            this.which = which;
        }

        @ScriptFunction
        public final String which() {
            return which;
        }

        @ScriptFunction
        public final String name(IComputerAccess computer) {
            return computer.getAttachmentName();
        }

        @Override
        public String getType() {
            return "thing";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }

    /** Attaches a device of its own, as a wired modem attaches its network's peripherals. */
    public static class Hub implements IPeripheral {
        @Override
        public void attach(IComputerAccess computer) {
            computer.attachDevice("thing_7", new Thing("hub"));
        }

        @ScriptFunction
        public final void attachCopy(IComputerAccess computer) {
            computer.attachDevice("thing_left", new Thing("copy"));
        }

        @ScriptFunction
        public final void detachCopy(IComputerAccess computer) {
            computer.detachDevice("thing_left");
        }

        @ScriptFunction
        public final void detach7(IComputerAccess computer) {
            computer.detachDevice("thing_7");
        }

        @ScriptFunction
        public final void attach9(IComputerAccess computer) {
            computer.attachDevice("thing_9", new Thing("nine"));
        }

        @Override
        public String getType() {
            return "hub";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }
}
