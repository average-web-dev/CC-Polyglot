// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `gps` and `gps/promises` — positioning with modems (ROM modules /rom/lib/gps, /rom/lib/gps/promises, M5). Hosts
// (service `gps-host`, program `gps host x y z`, at the computer's position) answer; `locate` works out where this
// computer is (`gps/promises`: it waits for the answers). CC: Tweaked's wire format: CraftOS computers serve and locate
// too. A modem block measures distances from the computer it is attached to, a turtle's or pocket computer's
// modem from the turtle or the player.

declare module "gps" {
    interface LocateOptions {
        /** Seconds to wait for answers (config `gps.timeout`, default 2). */
        timeout?: number;
    }

    /** The modem channel of GPS requests and answers (CC: Tweaked's `gps.CHANNEL_GPS`). */
    const CHANNEL_GPS: 65534;
}

declare module "gps/promises" {
    import { Point } from "geometry";
    import { LocateOptions } from "gps";
    const CHANNEL_GPS: 65534;
    /**
     * Where this computer (turtle, player) is, from the distances to the hosts around; null if there is no unambiguous
     * answer, or the distances do not fit the hosts' positions.
     */
    function locate(options?: LocateOptions): Promise<Point | null>;
}

declare function require(id: "gps"): typeof import("gps");
declare function require(id: "gps/promises"): typeof import("gps/promises");
