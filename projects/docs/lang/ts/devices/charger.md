<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# devices/charger

## chargePlayerItem {#chargePlayerItem}

```ts
import peripheral from 'peripheral';

const [charger] = peripheral.find('charger');   // with a battery in the pocket computer's other slot
console.log(`${charger.chargePlayerItem(40)} FE into the offhand`);
```

## dischargePlayerItem {#dischargePlayerItem}

```ts
import peripheral from 'peripheral';

const [charger] = peripheral.find('charger');
console.log(`${charger.dischargePlayerItem(0, 1000)} FE from the first hotbar slot`);
```

## setAutoCharge {#setAutoCharge}

```ts
import peripheral from 'peripheral';

const [charger] = peripheral.find('charger');
charger.setAutoCharge(true);   // whatever the player holds is charged every tick
```

## isAutoCharge {#isAutoCharge}

```ts
import peripheral from 'peripheral';

const [charger] = peripheral.find('charger');
console.log(charger.isAutoCharge() ? 'charging the hands' : 'not charging');
```
