---
module: devices/drive
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# drive

A disk drive: it holds a floppy disk, a music disc, or a computer's or turtle's storage. A disk with
data is mounted on the computer as `/mnt/disk` (`/mnt/disk2`, … for further drives) or where the drive is told to mount
it. Putting a disk in and taking it out are announced on the bus as `disk` and `disk_eject`.

## isDiskPresent {#isDiskPresent}

Whether a disk is in the drive.

## getDiskLabel {#getDiskLabel}

The label of the disk, or nothing when there is no disk or it has no label.

## setDiskLabel {#setDiskLabel}

Sets the label of the disk, or clears it. Fails for a disk whose label cannot change (a music disc).

## hasData {#hasData}

Whether the disk holds data (a floppy disk, a computer).

## getMountPath {#getMountPath}

Where the disk is mounted, or nothing without a data disk.

## setMountPath {#setMountPath}

Mounts the drive's disks somewhere else on this computer (`/floppy`, `/mnt/data`): the disk moves there at once, and later disks go there too while the computer stays attached. Without a path, disks go back to the default. Gives the new path, or nothing without a data disk. Fails when something else is at that path, or the path is the root or inside `/rom`.

## unmount {#unmount}

Removes the disk's mount from this computer; the disk stays in the drive and is mounted again when the disk changes. Gives whether a mount was removed.

## hasAudio {#hasAudio}

Whether the disk is a music disc.

## getAudioTitle {#getAudioTitle}

The title of the music disc, or nothing.

## playAudio {#playAudio}

Plays the music disc.

## stopAudio {#stopAudio}

Stops the music disc.

## ejectDisk {#ejectDisk}

Drops the disk out of the drive.

## getDiskID {#getDiskID}

The id of the disk, or nothing for a disk without one.
