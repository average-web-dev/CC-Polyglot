// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A bucket equipped on a turtle (#104 P2) is a tank of 1000 mB. Filling and emptying it swaps the item (a bucket, a
// water bucket), but the device stays the same: one type and id, no detach / attach, and the wrapped device works on.
// In front: a water source (walled in). Above: an empty cauldron. Slot 0: an empty bucket.
import peripheral from 'peripheral';
import system from 'system';
import turtle from 'turtle';

type Bucket = Device<IPeripheral & AbstractFluidMethods & EquipmentTankExtras>;

function tick(): Promise<void> {
    return new Promise((resolve) => setTimeout(resolve, 100));
}

/** The bucket's fluid as text, for comparing. */
function fluid(bucket: Bucket): string {
    let held = bucket.tanks().values().next().value;
    return held === undefined ? 'empty' : `${held.name} ${held.amount}`;
}

/** The equipped bucket's device as the device list reports it now. */
function listed(): string {
    let [device] = peripheral.find('turtle_equipment');
    return device === undefined ? 'none' : `${device.id} ${device.types.join(',')}`;
}

turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the bucket');
await tick();

let changes: string[] = [];
system.on('peripheral', (id) => changes.push(`attach ${id}`));
system.on('peripheral_detach', (id) => changes.push(`detach ${id}`));

let [bucket] = peripheral.find('turtle_equipment') as Bucket[];
test.assert(bucket !== undefined, 'the bucket is a device');
test.eq('minecraft:bucket', bucket.types[0], 'the type of every bucket');
test.assert(bucket.types.includes('fluid_storage'), `types: ${bucket.types.join(', ')}`);
test.assert(bucket.id.startsWith('minecraft:bucket_'), `id: ${bucket.id}`);
let before = listed();
test.eq('empty', fluid(bucket));

test.eq(0, bucket.pump(250), 'a part of a bucket is refused');
test.eq(1000, bucket.pump(), 'pump the water source');
test.eq('minecraft:water 1000', fluid(bucket), 'the same wrapped device sees the water');
test.eq(before, listed(), 'a water bucket is the same device');

test.eq(1000, bucket.pourUp(), 'pour into the cauldron');
test.eq('empty', fluid(bucket));
test.eq(1000, bucket.pumpUp(), 'pump the cauldron empty');
test.eq(1000, bucket.pour(), 'pour a water source back');
test.eq(before, listed(), 'still the same device');

await tick();
test.eq('', changes.join('; '), 'no device was detached or attached');

export {};
