"""디버그 센서 재생용 합성 주행 기록 생성(2026-12-17 XR 시제품).

기기 자세: 세로로 세워 들고(XR 헤드셋이면 정면을 봄) 차 앞쪽을 바라봄. 기기 좌표: x=오른쪽, y=위, z=사용자 쪽(앞 = -z).
구간: 직진 → 가속 → 왼쪽 커브(차체 롤 +5°) → 짧은 그늘(0.8초, 터널로 오인하면 안 됨) → 오른쪽 커브(-5°)
      → 급제동(피치 +3°) → 정차 → 터널(10초, 40 lux) → 낮 직진 → 해질녘(16:50→18:10, 밝기도 서서히) 중 왼쪽 커브 → 밤 직진.
실행: py scripts/gen_replay_csv.py app/src/test/resources/replay/synthetic.csv  (xr-poc 는 같은 파일을 app/src/debug/assets/replay/synthetic.csv 에도 복사해 디버그 재생에 쓴다)
"""
import math
import random
import sys

HZ = 50
G = 9.81
random.seed(7)


def env(t, a, b, ramp=1.0):
    """[a, b] 구간에서 1, 가장자리 ramp 초 동안 부드럽게(sin²)."""
    if t < a or t > b:
        return 0.0
    k = min(1.0, (t - a) / ramp, (b - t) / ramp)
    return math.sin(k * math.pi / 2) ** 2


def lerp_log(a, b, k):
    return math.exp(math.log(a) + (math.log(b) - math.log(a)) * k)


def sample(t):
    lat = -3.0 * env(t, 12, 18) + 3.0 * env(t, 22, 28) - 3.0 * env(t, 70, 76)
    lon = 1.5 * env(t, 5, 8) - 4.0 * env(t, 31, 35, 0.6)
    roll = math.radians(5.0) * (env(t, 12, 18) - env(t, 22, 28) + env(t, 70, 76))
    pitch = math.radians(3.0) * env(t, 31, 35, 0.6)
    yaw = 0.25 * (env(t, 12, 18) + env(t, 22, 28) + env(t, 70, 76))
    moving = 0.0 if 35 < t < 40 else 1.0
    n = 0.15 * moving
    lin = (lat + random.gauss(0, n), random.gauss(0, n), -lon + random.gauss(0, n))
    grav = (-math.sin(roll) * math.cos(pitch) * G + random.gauss(0, 0.03),
            math.cos(roll) * math.cos(pitch) * G + random.gauss(0, 0.03),
            math.sin(pitch) * G + random.gauss(0, 0.03))
    gyro = (random.gauss(0, 0.01), yaw + random.gauss(0, 0.01), random.gauss(0, 0.01))
    # 밝기·시각
    lux = 20000.0
    if 20.0 <= t < 20.8:
        lux = 2000.0  # 다리 밑 그늘(짧음)
    if 40 <= t < 50.5:
        lux = lerp_log(20000, 40, min(1, (t - 40) / 0.5)) if t < 50 else lerp_log(40, 20000, (t - 50) / 0.5)
    hour = 13.0
    if t >= 60:
        k = min(1.0, (t - 60) / 20.0)
        hour = 16 + 50 / 60 + k * (80 / 60)
        lux = lerp_log(20000, 8, k)
    if t >= 80:
        hour = 18 + 10 / 60 + (t - 80) / 60 * (10 / 60) * 6
        lux = 8.0
    return lin, grav, gyro, lux * (1 + random.gauss(0, 0.03)), hour


def main(out):
    total = 88.0
    with open(out, "w", newline="\n") as f:
        f.write("t_ms,lin_x,lin_y,lin_z,grav_x,grav_y,grav_z,gyro_x,gyro_y,gyro_z,lux,hour\n")
        for i in range(int(total * HZ)):
            t = i / HZ
            lin, grav, gyro, lux, hour = sample(t)
            vals = [*lin, *grav, *gyro]
            f.write(f"{int(t * 1000)}," + ",".join(f"{v:.3f}" for v in vals) + f",{lux:.1f},{hour:.3f}\n")


if __name__ == "__main__":
    main(sys.argv[1])
