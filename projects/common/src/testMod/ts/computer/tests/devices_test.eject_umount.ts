// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// umount removes a disk's mount (by path, by drive) until the disk changes; eject drops the disk out of the drive.
import fs from 'fs';
import peripheral from 'peripheral';
import systemPromises from 'system/promises';
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/os/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// The waits are loops at the top level: the conditions call the drive, which Rhino refuses inside an async function
// (its top-level await blocks instead).
const MAX_TICKS = 200;

// The drive attaches and mounts the disk a few ticks after the computer starts.
for (let ticks = 0; ticks < MAX_TICKS && peripheral.find('drive').length === 0; ticks++) await systemPromises.sleep(1);
test.assert(peripheral.find('drive').length > 0, 'timed out waiting for the drive');
let drive = peripheral.find('drive')[0];
for (let ticks = 0; ticks < MAX_TICKS && drive.getMountPath() === null; ticks++) await systemPromises.sleep(1);
test.assert(drive !== undefined && drive.isDiskPresent(), 'a drive with a disk');
test.eq('mnt/disk', drive.getMountPath(), 'mounted');
test.assert(fs.existsSync('/mnt/disk'), '/mnt/disk exists');

// df lists the disk as a file system of its own.
let df = run('df');
test.eq(0, df.status, df.err);
test.assert(/ \/mnt\/disk\n/.test(df.out), df.out);
test.assert(/ \/mnt\/disk\n$/.test(run('df', '/mnt/disk').out), 'df of the disk');

test.eq(2, run('umount').status, 'usage');
test.eq('umount: nowhere: Not a drive or a mount point\n', run('umount', 'nowhere').err);

let unmount = run('umount', '/mnt/disk');
test.eq(0, unmount.status, unmount.err);
test.eq(null, drive.getMountPath(), 'not mounted any more');
test.assert(!fs.existsSync('/mnt/disk'), '/mnt/disk is gone');
test.assert(drive.isDiskPresent(), 'the disk is still in the drive');
test.eq(`umount: ${drive.id}: Not mounted\n`, run('umount', drive.id).err, 'unmounting twice');

let eject = run('eject');
test.eq(0, eject.status, eject.err);
for (let ticks = 0; ticks < MAX_TICKS && drive.isDiskPresent(); ticks++) await systemPromises.sleep(1);
test.assert(!drive.isDiskPresent(), 'timed out waiting for the disk to be ejected');
test.eq(`eject: ${drive.id}: No disk\n`, run('eject', drive.id).err, 'nothing to eject');

export {};
