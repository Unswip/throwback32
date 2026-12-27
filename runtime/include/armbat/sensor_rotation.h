// Throwback32 file, GPL-3.0-or-later; see LICENSE.
//
// The platform reports sensors in the phone's natural (upright) frame. The guest's
// virtual screen says ROTATION_0 however the phone is held, so a game reads those
// axes as screen axes: held sideways, gravity on x looks like a full tilt to one
// side. The events are turned into the screen's frame before the guest sees them.
#pragma once

#include <atomic>
#include <cmath>

namespace armbat {

// The panel's Surface.ROTATION_* (0..3), set by GuestSensors.
inline std::atomic<int> g_sensor_rotation{0};

inline void RotateXY(float* v, int rotation) {
    const float x = v[0];
    const float y = v[1];
    switch (rotation) {
        case 1: v[0] = -y; v[1] = x; break;
        case 2: v[0] = -x; v[1] = -y; break;
        case 3: v[0] = y; v[1] = -x; break;
        default: break;
    }
}

// [type] is ASENSOR_TYPE_*; [data] is the event's data array.
inline void RotateSensorData(int type, float* data, int rotation) {
    if (rotation == 0) {
        return;
    }
    switch (type) {
        case 1:   // accelerometer
        case 2:   // magnetic field
        case 4:   // gyroscope
        case 9:   // gravity
        case 10:  // linear acceleration
            RotateXY(data, rotation);
            break;
        case 14:  // magnetic field, uncalibrated: values then bias
        case 16:  // gyroscope, uncalibrated
        case 35:  // accelerometer, uncalibrated
            RotateXY(data, rotation);
            RotateXY(data + 3, rotation);
            break;
        case 11:  // rotation vector
        case 15:  // game rotation vector
        case 20: {  // geomagnetic rotation vector
            // quaternion (x, y, z, w) times the screen-to-device turn about z
            const float half = -0.5F * 1.57079632679F * static_cast<float>(rotation);
            const float s = std::sin(half);
            const float c = std::cos(half);
            const float x = data[0], y = data[1], z = data[2], w = data[3];
            data[0] = x * c + y * s;
            data[1] = y * c - x * s;
            data[2] = z * c + w * s;
            data[3] = w * c - z * s;
            break;
        }
        default:
            break;
    }
}

}  // namespace armbat
