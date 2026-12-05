// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// umount removes a disk's mount (by path, by drive) until the disk changes; eject drops the disk out of the drive.
import fs from 'fs';
import peripheral from 'peripheral';
import system from 'system';
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/os/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// The disk is mounted a tick after the drive attaches.
system.sleep(5);
let drive = peripheral.find('drive')[0];
test.assert(drive !== undefined && drive.isDiskPresent(), 'a drive with a disk');
test.eq('mnt/disk', drive.getMountPath(), 'mounted');
test.assert(fs.existsSync('/mnt/disk'), '/mnt/disk exists');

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
system.sleep(5);
test.assert(!drive.isDiskPresent(), 'the disk is out');
test.eq(`eject: ${drive.id}: No disk\n`, run('eject', drive.id).err, 'nothing to eject');

export {};
