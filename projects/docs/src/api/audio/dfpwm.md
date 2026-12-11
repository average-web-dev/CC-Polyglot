---
module: audio/dfpwm
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio/dfpwm

<!-- seed -->

## SAMPLE_RATE {#SAMPLE_RATE}

<!-- seed -->
Samples per second: 48000.

## Encoder {#Encoder}

<!-- seed -->


## Encoder.encode {#Encoder.encode}

<!-- seed -->
Encode the next samples of the stream; samples that do not fill a byte (8 samples) wait for the next call.

## Encoder.flush {#Encoder.flush}

<!-- seed -->
End the stream: left-over samples are padded with silence into a last byte (empty if there are none).

## Decoder {#Decoder}

<!-- seed -->


## Decoder.decode {#Decoder.decode}

<!-- seed -->
Decode the next bytes of the stream: 8 samples per byte.

## encode {#encode}

<!-- seed -->
A whole sound at once; a final group of fewer than 8 samples is padded with silence.

## decode {#decode}

<!-- seed -->

