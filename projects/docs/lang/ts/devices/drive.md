<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# drive

## isDiskPresent {#isDiskPresent}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
if (!drive.isDiskPresent()) console.log('Insert a disk.');
```

## getDiskLabel {#getDiskLabel}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
console.log(drive.getDiskLabel() ?? 'The disk has no label.');
```

## setDiskLabel {#setDiskLabel}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
drive.setDiskLabel('Backups');
```

## hasData {#hasData}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
if (drive.hasData()) console.log(`Files under ${drive.getMountPath()}`);
```

## getMountPath {#getMountPath}

```ts
import peripheral from 'peripheral';
import fs from 'fs';

const [drive] = peripheral.find('drive');
const mount = drive.getMountPath();
if (mount !== null) console.log(fs.readdirSync(mount));
```

## setMountPath {#setMountPath}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
console.log(drive.setMountPath('/mnt/backup'));   // the path it is mounted at now
```

## unmount {#unmount}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
if (drive.unmount()) console.log('The disk can be taken out safely.');
```

## hasAudio {#hasAudio}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
if (drive.hasAudio()) drive.playAudio();
```

## getAudioTitle {#getAudioTitle}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
console.log(`Now playing: ${drive.getAudioTitle() ?? 'nothing'}`);
```

## playAudio {#playAudio}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
drive.playAudio();   // the music disc in the drive
```

## stopAudio {#stopAudio}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
drive.playAudio();
setTimeout(() => drive.stopAudio(), 10_000);
```

## ejectDisk {#ejectDisk}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
drive.ejectDisk();   // drops it in front of the drive
```

## getDiskID {#getDiskID}

```ts
import peripheral from 'peripheral';

const [drive] = peripheral.find('drive');
const id = drive.getDiskID();
if (id !== null) console.log(`Floppy disk #${id}`);
```
