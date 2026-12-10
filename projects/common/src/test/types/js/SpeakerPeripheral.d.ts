interface SpeakerPeripheral extends IPeripheral {
    type: 'speaker';
    /** Plays a note block note through the speaker. */
    playNote(instrument: string, volume?: number, pitch?: number): boolean;
    /** Plays a Minecraft sound through the speaker. */
    playSound(name: string, volume?: number, pitch?: number): boolean;
    /** Attempt to stream some audio data to the speaker. */
    playAudio(audio: Int8Array | number[], volume?: number): boolean;
    /** Stop all audio being played by this speaker. */
    stop(): void;
}
