---
module: peripheral
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# peripheral

The devices of the computer: on its sides, equipped on a turtle or pocket computer, and behind wired modems. A program
finds them, asks what they are and calls their functions. What each kind of device can do is on its type's page,
under "Device types" in the [API index](./index.md).

### Naming a device
Every device has an id (`monitor_3`) and a UUID, the same on every computer, stored with the device: a block keeps
them until it is broken, a turtle or pocket upgrade while it is equipped. The UUID is random, like a Linux file
system's. A device is named by its id, its UUID, its path in `/dev` (`/dev/monitor0`, `/dev/by-uuid/<uuid>`) or the
side it is on.

### Types
A device has a primary type and may have more: a chest is an `inventory`, a tank of another mod may be a
`fluid_storage` and an `energy_storage`. Blocks of any mod that hold items, fluids or energy have the storage types on
NeoForge and Fabric alike. A computer holds nothing itself: storages move things between each other, naming the other
device by its id. An item in a turtle's module slot has the type its placed block has (`cc_polyglot:tank`) and is also a
`turtle_module`, one on a pocket computer a `pocket_equipment`; a compass is a `compass`, a pocket computer's charger a `charger`.

## list {#list}

Every attached device, sorted by id: its id, UUID, types and path in `/dev`.

## get {#get}

A device named by id, UUID or path, or nothing when it is not attached.

## wrap {#wrap}

A device as an object with its functions, or nothing when it is not attached.

## find {#find}

Every attached device of a type (primary or not), as objects with their functions; a filter can pick some of them.

## on {#on}

Calls a function when a device is attached (`attach`) or detached (`detach`), on a side or through a cable, with the
device's id. These are the native events `device_attach` and `device_detach`; the function belongs to the program
that added it.

## once {#once}

Like `on`, but only for the next time.

## off {#off}

Stops calling a function that `on` or `once` added.

## getNames {#getNames}

The ids of every attached device, on a side or behind a modem, sorted.

## getDeviceOn {#getDeviceOn}

The id of the device on a side, or nothing.

## getUuid {#getUuid}

The UUID of a device, kept with the device next to its id.

## isPresent {#isPresent}

Whether a device is attached.

## getType {#getType}

The types of a device: its primary type first, then the others.

## hasType {#hasType}

Whether a device has a type, primary or not.

## getMethods {#getMethods}

The names of the functions a device has.

## call {#call}

Calls a function of a device with arguments and gives its result. Errors about the arguments name the device's
function and its own arguments.

## DeviceInfo {#DeviceInfo}

A device, as `list` and `get` report it at the time of the call.

- `id` (string): its id, `<type>_<n>`, the same on every computer.
- `uuid` (string): its UUID, kept with the device next to its id (as a file system's UUID on Linux).
- `types` (list of strings): its types: the main type first, then any others.
- `path` (string, optional): its device file, such as `/dev/monitor0`, once the system named it.

## IPeripheral {#IPeripheral}

What every wrapped device has.

- `type` (string): the device's main type.
