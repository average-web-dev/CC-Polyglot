/** Which way a pocket computer faces. */
interface PocketFacing {
    /** East (+1) or west (-1), if that is the nearest direction. */
    x: number;
    /** Always 0. */
    y: number;
    /** South (+1) or north (-1), if that is the nearest direction. */
    z: number;
    /** The exact horizontal angle in degrees: 0 south, 90 west, -90 east, -180 north. */
    yaw: number;
    /** The exact vertical angle in degrees: -90 up, 90 down. */
    pitch: number;
}
