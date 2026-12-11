---
module: devices/drive
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# drive

<!-- seed -->

## isDiskPresent {#isDiskPresent}

<!-- seed -->
Returns whether a disk is currently inserted in the drive.

## getDiskLabel {#getDiskLabel}

<!-- seed -->
Returns the label of the disk in the drive if available.

## setDiskLabel {#setDiskLabel}

<!-- seed -->
Sets or clears the label for a disk.

## hasData {#hasData}

<!-- seed -->
Returns whether a disk with data is inserted.

## getMountPath {#getMountPath}

<!-- seed -->
Returns the mount path for the inserted disk.

## setMountPath {#setMountPath}

<!-- seed -->
Mount this drive's disks somewhere else on this computer, e.g.

## unmount {#unmount}

<!-- seed -->
Remove the mount of the inserted disk from this computer.

## hasAudio {#hasAudio}

<!-- seed -->
Returns whether a disk with audio is inserted.

## getAudioTitle {#getAudioTitle}

<!-- seed -->
Returns the title of the inserted audio disk.

## playAudio {#playAudio}

<!-- seed -->
Plays the audio in the inserted disk, if available.

## stopAudio {#stopAudio}

<!-- seed -->
Stops any audio that may be playing.

## ejectDisk {#ejectDisk}

<!-- seed -->
Ejects any disk that may be in the drive.

## getDiskID {#getDiskID}

<!-- seed -->
Returns the ID of the disk inserted in the drive.
