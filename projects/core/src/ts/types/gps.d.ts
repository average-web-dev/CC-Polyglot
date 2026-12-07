// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `gps` and `gps/promises` — positioning with modems (ROM modules /rom/lib/gps, /rom/lib/gps/promises, M5). Hosts
// (service `gps-host`, program `gps host x y z`) answer; `locate` works out where this computer's modem is.

declare module "gps" {
    import { Point } from "geometry";

    interface LocateOptions {
        /** Seconds to wait for answers (config `gps.timeout`, default 2). */
        timeout?: number;
    }

    /** The port the hosts listen on. */
    const GPS_PORT: 65534;

    /** Where the modem is, from the distances to the hosts around; null if there is no unambiguous answer. */
    function locate(options?: LocateOptions): Point | null;
}

declare module "gps/promises" {
    import { Point } from "geometry";
    import { LocateOptions } from "gps";
    const GPS_PORT: 65534;
    function locate(options?: LocateOptions): Promise<Point | null>;
}

declare function require(id: "gps"): typeof import("gps");
declare function require(id: "gps/promises"): typeof import("gps/promises");
