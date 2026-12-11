/** A direction in the world as a vector, as geometry's Vector has it: east is +x, up +y, south +z (north is -z). */
interface DirectionVector {
    /** East (+) or west (-). */
    x: number;
    /** Up (+) or down (-). */
    y: number;
    /** South (+) or north (-). */
    z: number;
}
