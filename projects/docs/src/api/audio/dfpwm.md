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
bit for bit, as what the speakers play. Lua's form is CC's `cc.audio.dfpwm`, taken whole: samples are a table of
numbers, the encoded data a string, and an encoder or decoder is a function.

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

## make_encoder {#make_encoder}

An encoder for one stream of samples, in Lua (CC's form of `Encoder`): a function that takes the next samples and gives
their bytes, keeping the stream's state between calls. A last group of fewer than 8 samples is padded with silence on
every call, so a stream is fed in multiples of 8 samples until its end.

## make_decoder {#make_decoder}

A decoder for one stream of bytes, in Lua (CC's form of `Decoder`): a function that takes the next bytes and gives their
samples, 8 per byte, keeping the stream's state between calls.
