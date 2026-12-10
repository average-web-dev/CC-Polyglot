interface DiskDrivePeripheral extends IPeripheral {
    type: 'drive';
    /** Returns whether a disk is currently inserted in the drive. */
    isDiskPresent(): boolean;
    /** Returns the label of the disk in the drive if available. */
    getDiskLabel(): string | null;
    /** Sets or clears the label for a disk. */
    setDiskLabel(label?: string): void;
    /** Returns whether a disk with data is inserted. */
    hasData(): boolean;
    /** Returns the mount path for the inserted disk. */
    getMountPath(): string | null;
    /** Mount this drive's disks somewhere else on this computer, e.g. */
    setMountPath(path?: string): string | null;
    /** Remove the mount of the inserted disk from this computer. */
    unmount(): boolean;
    /** Returns whether a disk with audio is inserted. */
    hasAudio(): boolean;
    /** Returns the title of the inserted audio disk. */
    getAudioTitle(): string | null;
    /** Plays the audio in the inserted disk, if available. */
    playAudio(): void;
    /** Stops any audio that may be playing. */
    stopAudio(): void;
    /** Ejects any disk that may be in the drive. */
    ejectDisk(): void;
    /** Returns the ID of the disk inserted in the drive. */
    getDiskID(): number | null;
}
