---
module: audio/dfpwm
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio/dfpwm

The DFPWM codec of the speakers: one bit per sample, 48,000 samples per second, in signed 8-bit samples (-128 to 127).
Encoders and decoders keep their state between calls, so a long sound can be handled in parts; the result is the same,
bit for bit, as what the speakers play.

## SAMPLE_RATE {#SAMPLE_RATE}

The samples per second: 48,000.

## Encoder {#Encoder}

An encoder for one stream of samples, keeping its state between calls.

## Encoder.encode {#Encoder.encode}

Encodes the next samples of the stream: 8 samples make a byte, samples left over wait for the next call.

## Encoder.flush {#Encoder.flush}

Ends the stream: the samples left over are padded with silence into a last byte (nothing when there are none).

## Decoder {#Decoder}

A decoder for one stream of bytes, keeping its state between calls.

## Decoder.decode {#Decoder.decode}

Decodes the next bytes of the stream: 8 samples per byte.

## encode {#encode}

Encodes a whole sound at once; a last group of fewer than 8 samples is padded with silence.

## decode {#decode}

Decodes a whole sound at once.
