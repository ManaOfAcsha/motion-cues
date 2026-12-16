"""RideDots 주행 기록(CSV)을 앱과 같은 계산으로 다시 돌려 보고하는 데스크톱 도구 (v0.17.0).

입력: 앱 설정 '이번 주행 기록하기'로 만든 ride_*.csv, 또는 scripts/gen_replay_csv.py 로 만든 합성 기록.
보고:
  1) 자동 투명화(see-through)가 켜진 횟수·시각 (motion/SeeThrough.kt 와 같은 계산)
  2) 밤·터널 '바깥 보임' 값(0..1) 시간표 (context/OutsideVisibility.kt 와 같은 계산)
  3) 미리 알림 지표: 큰 움직임(좌우 가속·제동)의 정점보다 몇 초 먼저 켜졌나, 놓친 비율, 분당 헛켜짐
계산 경로(앱과 같음): 중력 뺀 가속 → 차량 기준 좌우·앞뒤(Orientation.toRide) → 영점 제거·저역 필터(MotionProcessor)
  → 손 움직임 보류(HandMotionGuard·CuePipeline 60ms 지연) → SeeThroughDetector. 빛은 0.2초(10줄)마다 OutsideVisibility 에 넣는다.
앱 쪽 같은 계산의 JVM 테스트: app/src/test/.../motion/RideReplayTest.kt (합성 기록에서 두 결과가 같아야 한다 — --selftest).

실행:
  py scripts/analyze_ride.py ride_20261217_083000.csv
  py scripts/analyze_ride.py --selftest
외부 패키지 없음(파이썬 3.9+ 표준 라이브러리만).
"""
import argparse
import bisect
import datetime as dt
import math
import os
import sys

# ---------------------------------------------------------------- 벡터

def add(a, b): return (a[0] + b[0], a[1] + b[1], a[2] + b[2])
def sub(a, b): return (a[0] - b[0], a[1] - b[1], a[2] - b[2])
def mul(a, s): return (a[0] * s, a[1] * s, a[2] * s)
def neg(a): return (-a[0], -a[1], -a[2])
def dot(a, b): return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
def cross(a, b): return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
def norm(a): return math.sqrt(dot(a, a))
def normalized(a):
    n = norm(a)
    return (0.0, 0.0, 0.0) if n < 1e-6 else mul(a, 1.0 / n)

ZERO = (0.0, 0.0, 0.0)
X = (1.0, 0.0, 0.0); Y = (0.0, 1.0, 0.0); Z = (0.0, 0.0, 1.0)


# ---------------------------------------------------------------- motion/MotionMath.kt

class LowPass:
    def __init__(self, cutoff_hz, initial=None):
        self.cutoff_hz = cutoff_hz; self.initial = initial; self.state = initial
    def reset(self): self.state = self.initial
    @property
    def value(self): return self.state if self.state is not None else ZERO
    def update(self, x, dt_sec):
        prev = self.state
        if prev is None:
            self.state = x; return x
        if dt_sec <= 0: return prev
        rc = 1.0 / (2.0 * math.pi * self.cutoff_hz)
        alpha = dt_sec / (rc + dt_sec)
        self.state = add(prev, mul(sub(x, prev), alpha))
        return self.state


def screen_axes(rotation):
    r = rotation & 3
    if r == 1: return neg(Y), X
    if r == 2: return neg(X), neg(Y)
    if r == 3: return Y, neg(X)
    return X, Y


def _horizontal(v, up): return sub(v, mul(up, dot(v, up)))


def to_ride(linear, gravity, rotation):
    """Orientation.toRide → (lateral +오른쪽, longitudinal +앞) 또는 None."""
    up = normalized(gravity)
    if up == ZERO: return None
    s_right, s_up = screen_axes(rotation)
    right = _horizontal(s_right, up)
    if norm(right) >= 0.3:
        right = normalized(right)
        forward = normalized(cross(up, right))
    else:
        back = _horizontal(neg(Z), up)
        forward = normalized(back if norm(back) >= 0.3 else _horizontal(s_up, up))
        if forward == ZERO: return None
        right = normalized(cross(forward, up))
    ref = _horizontal(add(neg(Z), s_up), up)
    if norm(ref) >= 0.2 and dot(forward, ref) < 0:
        forward = neg(forward); right = neg(right)
    h = _horizontal(linear, up)
    return dot(h, right), dot(h, forward)


class MotionProcessor:
    def __init__(self, cutoff_hz=2.0, bias_cutoff_hz=0.01, bias_gate=0.4, bias_max=0.3):
        self.cutoff_hz = cutoff_hz; self.bias_gate = bias_gate; self.bias_max = bias_max
        self.smooth = LowPass(cutoff_hz, ZERO); self.bias = LowPass(bias_cutoff_hz, ZERO)
        self.last_ns = 0; self.last_ride = (0.0, 0.0)

    def _dt(self, ts_ns):
        d = 0.0 if self.last_ns == 0 else min(max((ts_ns - self.last_ns) / 1e9, 0.0), 0.5)
        self.last_ns = ts_ns
        return d

    def process(self, linear, gravity, rotation, ts_ns):
        d = self._dt(ts_ns)
        ride = to_ride(linear, gravity, rotation)
        if ride is None: return
        raw = (ride[0], ride[1], 0.0)
        b = self.bias.update(raw, d) if norm(sub(raw, self.bias.value)) < self.bias_gate else self.bias.value
        max_b = min(self.bias_max, self.bias_gate * 0.75)
        if norm(b) > max_b: self.bias.state = mul(normalized(b), max_b)
        f = self.smooth.update(sub(raw, self.bias.value), d)
        self.last_ride = (f[0], f[1])

    def hold(self, ts_ns, relax_tau=0.0):
        d = self._dt(ts_ns)
        if relax_tau > 0 and d > 0:
            k = math.exp(-d / relax_tau)
            self.smooth.state = mul(self.smooth.value, k)
            self.last_ride = (self.last_ride[0] * k, self.last_ride[1] * k)


NEVER = -(2 ** 61)


class HandMotionGuard:
    def __init__(self, gyro_threshold=1.0, sustain_ms=120, gap_ms=100, settle_ms=300, hold_ms=500):
        self.th = gyro_threshold; self.sustain = sustain_ms; self.gap = gap_ms; self.settle = settle_ms; self.hold = hold_ms
        self.last_fast = NEVER; self.run_start = NEVER; self.last_confirmed = NEVER

    def on_gyro(self, rate, now):
        if rate < self.th:
            self.run_start = NEVER; return
        if self.run_start == NEVER or now - self.last_fast > self.gap: self.run_start = now
        self.last_fast = now
        if now - self.run_start >= self.sustain: self.last_confirmed = now

    def hand_moving_at(self, t): return t - self.last_confirmed <= self.hold
    def holding_at(self, t): return t - self.last_fast <= self.settle or self.hand_moving_at(t)


class CuePipeline:
    """CuePipeline.onAccel 중 점 계산(lastRide)에 영향을 주는 부분만: 60ms 지연 버퍼 + 손 움직임 보류."""
    INPUT_DELAY_MS = 60; MAX_PENDING = 64; HAND_RELAX_TAU_SEC = 1.5

    def __init__(self, cutoff_hz=2.0, has_gyro=True):
        self.processor = MotionProcessor(cutoff_hz); self.guard = HandMotionGuard(); self.has_gyro = has_gyro; self.pending = []

    def on_gyro(self, rate, now): self.guard.on_gyro(rate, now)

    def on_accel(self, linear, gravity, rotation, ts_ns, now):
        guarded = self.has_gyro
        self.pending.append((linear, gravity, rotation, ts_ns, now))
        while len(self.pending) > self.MAX_PENDING: self.pending.pop(0)
        while self.pending and now - self.pending[0][4] >= self.INPUT_DELAY_MS:
            lin, g, rot, ns, at = self.pending.pop(0)
            if guarded and self.guard.holding_at(at):
                self.processor.hold(ns, self.HAND_RELAX_TAU_SEC if self.guard.hand_moving_at(at) else 0.0)
            else:
                self.processor.process(lin, g, rot, ns)


# ---------------------------------------------------------------- motion/SeeThrough.kt

class SeeThroughDetector:
    def __init__(self, enter_lat=2.2, enter_lon=2.8, enter_yaw=0.30, exit_ratio=0.6, hold_ms=800, min_on_ms=1500, smooth_tau=0.15, fade_tau=0.10):
        self.enter_lat = enter_lat; self.enter_lon = enter_lon; self.enter_yaw = enter_yaw; self.exit_ratio = exit_ratio
        self.hold_ms = hold_ms; self.min_on_ms = min_on_ms; self.smooth_tau = smooth_tau; self.fade_tau = fade_tau
        self.active = False; self.level = 0.0; self.count = 0; self.lat = self.lon = self.yaw = 0.0
        self.last_ns = 0; self.on_since = 0; self.quiet_since = None

    def update(self, lateral, longitudinal, yaw_rate, ts_ns, now):
        d = 0.0 if self.last_ns == 0 else min(max((ts_ns - self.last_ns) / 1e9, 0.0), 0.5)
        self.last_ns = ts_ns
        k = 1.0 - math.exp(-d / self.smooth_tau) if d > 0 else 1.0
        self.lat += (lateral - self.lat) * k; self.lon += (longitudinal - self.lon) * k; self.yaw += (abs(yaw_rate) - self.yaw) * k
        strong = abs(self.lat) >= self.enter_lat or abs(self.lon) >= self.enter_lon or self.yaw >= self.enter_yaw
        calm = abs(self.lat) < self.enter_lat * self.exit_ratio and abs(self.lon) < self.enter_lon * self.exit_ratio and self.yaw < self.enter_yaw * self.exit_ratio
        changed = False
        if not self.active:
            if strong:
                self.active = True; self.on_since = now; self.quiet_since = None; self.count += 1; changed = True
        else:
            if not calm: self.quiet_since = None
            elif self.quiet_since is None: self.quiet_since = now
            if self.quiet_since is not None and now - self.quiet_since >= self.hold_ms and now - self.on_since >= self.min_on_ms:
                self.active = False; changed = True
        target = 1.0 if self.active else 0.0
        self.level = self.level + (target - self.level) * (1 - math.exp(-d / self.fade_tau)) if d > 0 else target
        if abs(self.level - target) < 0.01: self.level = target
        return changed


# ---------------------------------------------------------------- context/OutsideVisibility.kt

ZONES = {
    "Asia/Seoul": (37.5, 127.0), "Asia/Tokyo": (35.7, 139.7), "Asia/Shanghai": (31.2, 121.5),
    "America/New_York": (40.7, -74.0), "America/Los_Angeles": (34.0, -118.2), "Europe/London": (51.5, -0.1),
    "Europe/Berlin": (52.5, 13.4), "Europe/Paris": (48.9, 2.35), "Australia/Sydney": (-33.9, 151.2),
}


def solar_elevation_deg(epoch_ms, lat_deg, lon_deg):
    days = epoch_ms / 86_400_000.0 + 2440587.5 - 2451545.0
    g = math.radians(math.fmod(357.529 + 0.98560028 * days, 360))
    q = math.fmod(280.459 + 0.98564736 * days, 360)
    lam = math.radians(q + 1.915 * math.sin(g) + 0.020 * math.sin(2 * g))
    eps = math.radians(23.439 - 0.00000036 * days)
    decl = math.asin(math.sin(eps) * math.sin(lam))
    ra = math.atan2(math.cos(eps) * math.sin(lam), math.cos(lam))
    gmst = math.fmod(18.697374558 + 24.06570982441908 * days, 24)
    ha = math.radians(gmst * 15 + lon_deg) - ra
    lat = math.radians(lat_deg)
    return math.degrees(math.asin(math.sin(lat) * math.sin(decl) + math.cos(lat) * math.cos(decl) * math.cos(ha)))


def night_factor(elev):
    t = min(max((3.0 - elev) / 11.0, 0.0), 1.0)
    return t * t * (3 - 2 * t)


class OutsideVisibility:
    def __init__(self, drop_ratio=8.0, exit_ratio=3.0, enter_ms=2500, exit_ms=1500, rise_tau=3.0, fall_tau=10.0, baseline_tau=4.0, fast_tau=0.5):
        self.drop = drop_ratio; self.exit = exit_ratio; self.enter_ms = enter_ms; self.exit_ms = exit_ms
        self.rise = rise_tau; self.fall = fall_tau; self.base_tau = baseline_tau; self.fast_tau = fast_tau
        self.factor = 0.0; self.night = 0.0; self.tunnel = False; self.conf = 0.0; self.lux = float("nan"); self.base_lux = float("nan")
        self.covered = False; self.count = 0
        self.fast = None; self.base = None; self.dark_since = None; self.bright_since = None; self.last_ns = 0; self.last_update = None

    def on_proximity(self, near): self.covered = near

    def on_light(self, lux, ts_ns, now):
        if self.covered:
            self.last_ns = ts_ns; return False
        l = math.log(max(lux, 0.5)); self.lux = lux
        d = 0.0 if self.last_ns == 0 else min(max((ts_ns - self.last_ns) / 1e9, 0.0), 2.0)
        self.last_ns = ts_ns
        if self.fast is None:
            self.fast = l; self.base = l
        elif d > 0:
            self.fast += (l - self.fast) * (1 - math.exp(-d / self.fast_tau))
            if not self.tunnel: self.base += (self.fast - self.base) * (1 - math.exp(-d / self.base_tau))
        self.base_lux = math.exp(self.base)
        self.conf = min(max((self.base - math.log(50)) / (math.log(1000) - math.log(50)), 0.0), 1.0)
        ratio = math.exp(self.base - self.fast)
        changed = False
        if not self.tunnel:
            if ratio >= self.drop and self.conf > 0:
                if self.dark_since is None: self.dark_since = now
                if now - self.dark_since >= self.enter_ms:
                    self.tunnel = True; self.count += 1; self.bright_since = None; changed = True
            else:
                self.dark_since = None
        else:
            if ratio <= self.exit:
                if self.bright_since is None: self.bright_since = now
                if now - self.bright_since >= self.exit_ms:
                    self.tunnel = False; self.dark_since = None; changed = True
            else:
                self.bright_since = None
        return changed

    def update(self, epoch_ms, lat, lon, now):
        self.night = night_factor(solar_elevation_deg(epoch_ms, lat, lon))
        tun = max(self.conf, 0.6) if self.tunnel else 0.0
        target = max(self.night, tun)
        if self.last_update is None:
            self.factor = target; self.last_update = now; return
        d = min(max((now - self.last_update) / 1000.0, 0.0), 5.0)
        self.last_update = now
        tau = self.rise if target > self.factor else self.fall
        self.factor += (target - self.factor) * (1 - math.exp(-d / tau))


# ---------------------------------------------------------------- 읽기

def read_csv(path):
    meta = {}
    rows = []
    cols = None
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line: continue
            if line.startswith("#"):
                for part in line[1:].split("·"):
                    if "=" in part:
                        k, v = part.strip().split("=", 1); meta[k.strip()] = v.strip()
                continue
            if line.startswith("t_ms"):
                cols = [c.strip() for c in line.split(",")]; continue
            vals = [float(x) for x in line.split(",")]
            rows.append(vals)
    if cols is None:
        cols = ["t_ms", "lin_x", "lin_y", "lin_z", "grav_x", "grav_y", "grav_z", "gyro_x", "gyro_y", "gyro_z", "lux", "hour"][: len(rows[0])]
    return meta, cols, rows


# ---------------------------------------------------------------- 재생

def replay(path, tz_id=None, date=None, cutoff_hz=2.0, light_every=10):
    meta, cols, rows = read_csv(path)
    ix = {c: i for i, c in enumerate(cols)}
    tz_id = tz_id or meta.get("tz") or "Asia/Seoul"
    off_min = float(meta.get("tz_offset_min", "540" if tz_id == "Asia/Seoul" else "0"))
    lat, lon = ZONES.get(tz_id, (40.0, off_min / 60.0 * 15.0))
    if date is None: date = "2026-12-17"
    day0 = int((dt.datetime.fromisoformat(date).replace(tzinfo=dt.timezone.utc).timestamp() - off_min * 60) * 1000)

    pipe = CuePipeline(cutoff_hz); st = SeeThroughDetector(); vis = OutsideVisibility()
    ons, offs, t_on, t_off, timeline, ride_raw = [], [], [], [], [], []
    last_vis = None
    for idx, r in enumerate(rows):
        t = int(r[0]); ns = t * 1_000_000
        gyro = (r[7], r[8], r[9]); rate = norm(gyro)
        pipe.on_gyro(rate, t)
        lin = (r[1], r[2], r[3]); grav = (r[4], r[5], r[6])
        rot = int(r[ix["rotation"]]) if "rotation" in ix else 0
        pipe.on_accel(lin, grav, rot, ns, t)
        lr = pipe.processor.last_ride
        if st.update(lr[0], lr[1], rate, ns, t): (ons if st.active else offs).append(t / 1000.0)
        rr = to_ride(lin, grav, rot); ride_raw.append((t / 1000.0, rr[0] if rr else 0.0, rr[1] if rr else 0.0))
        lux = r[ix["lux"]] if "lux" in ix else float("nan")
        if "prox_near" in ix and r[ix["prox_near"]] >= 0: vis.on_proximity(r[ix["prox_near"]] >= 1)
        if not math.isnan(lux) and idx % light_every == 0 and vis.on_light(lux, ns, t): (t_on if vis.tunnel else t_off).append(t / 1000.0)
        if "epoch_ms" in ix: epoch = int(r[ix["epoch_ms"]])
        elif "hour" in ix and r[ix["hour"]] >= 0: epoch = day0 + int(r[ix["hour"]] * 3_600_000)
        else: epoch = None
        if epoch is not None and (last_vis is None or t - last_vis >= 100):
            last_vis = t
            vis.update(epoch, lat, lon, t)
            timeline.append((t / 1000.0, vis.night, vis.tunnel, vis.factor, vis.lux))
    dur = rows[-1][0] / 1000.0 if rows else 0.0
    return dict(on=ons, off=offs, tunnel_on=t_on, tunnel_off=t_off, timeline=timeline, ride=ride_raw, duration=dur, tz=tz_id, rows=len(rows))


# ---------------------------------------------------------------- 미리 알림 지표

def find_events(ride, lat_th, brake_th, smooth_s=0.3, merge_s=1.0):
    """정답 쪽 '큰 움직임' — 감지기와 독립: 원래 가속(필터·영점 제거 없음)을 앞뒤 0.3초 이동 평균한 값으로 정한다(미래 값도 쓴다)."""
    n = len(ride)
    if n == 0: return []
    ts = [r[0] for r in ride]
    step = (ts[-1] - ts[0]) / max(1, n - 1) or 0.02
    w = max(1, int(round(smooth_s / step / 2)))
    pre_lat = [0.0]; pre_lon = [0.0]
    for _, la, lo in ride:
        pre_lat.append(pre_lat[-1] + la); pre_lon.append(pre_lon[-1] + lo)
    lat_s, brake_s = [], []
    for i in range(n):
        a, b = max(0, i - w), min(n, i + w + 1)
        lat_s.append((pre_lat[b] - pre_lat[a]) / (b - a))
        brake_s.append(-(pre_lon[b] - pre_lon[a]) / (b - a))  # 제동 = 앞뒤 가속의 음수
    events = []
    cur = None
    for i in range(n):
        strong = abs(lat_s[i]) >= lat_th or brake_s[i] >= brake_th
        if strong:
            if cur is None or ts[i] - cur["end"] > merge_s:
                cur = {"start": ts[i], "end": ts[i], "i0": i, "i1": i, "max": 0.0, "kind": ""}; events.append(cur)
            cur["end"] = ts[i]; cur["i1"] = i
            v_lat, v_br = abs(lat_s[i]) / lat_th, brake_s[i] / brake_th
            if max(v_lat, v_br) > cur["max"]:
                cur["max"] = max(v_lat, v_br)
                cur["kind"] = "좌우" if v_lat >= v_br else "제동"
                cur["peak_ms2"] = abs(lat_s[i]) if v_lat >= v_br else brake_s[i]
    # 정점 = 그 움직임 최대값의 95% 에 처음 닿은 때(평평한 구간에서는 잡음이 정점을 정하지 않게)
    for e in events:
        for i in range(e["i0"], e["i1"] + 1):
            if max(abs(lat_s[i]) / lat_th, brake_s[i] / brake_th) >= 0.95 * e["max"]:
                e["peak"] = ts[i]; break
    return events


def anticipation(on, off, events, duration, pre_s=3.0, post_s=1.0):
    intervals = []
    for i, t in enumerate(on):
        intervals.append((t, off[i] if i < len(off) else float("inf")))
    rows = []
    hits = early = 0
    for e in events:
        w0 = e["start"] - pre_s
        # 감지: [시작-pre, 끝+post] 안에서 켜졌거나, 움직임이 시작될 때 이미 켜져 있던 것(앞 움직임에서 이미 꺼진 것은 아님)
        cover = [iv for iv in intervals if w0 <= iv[0] <= e["end"] + post_s] or [iv for iv in intervals if iv[0] < w0 and iv[1] >= e["start"]]
        if cover:
            hits += 1; lead = e["peak"] - cover[0][0]  # + = 정점보다 먼저, - = 늦게
            if lead > 0: early += 1
        else:
            lead = None
        rows.append((e, lead))
    fa = [t for t in on if not any(e["start"] - pre_s <= t <= e["end"] + post_s for e in events)]
    minutes = duration / 60.0 if duration > 0 else float("nan")
    leads = sorted(l for _, l in rows if l is not None)
    return dict(rows=rows, hits=hits, early=early, n=len(events), hit_rate=(hits / len(events) if events else float("nan")),
                early_rate=(early / len(events) if events else float("nan")),
                false_alarms=fa, fa_per_min=(len(fa) / minutes if minutes == minutes and minutes > 0 else float("nan")),
                lead_median=(leads[len(leads) // 2] if leads else float("nan")))


# ---------------------------------------------------------------- 보고

def report(path, args):
    r = replay(path, args.tz, args.date, args.cutoff, args.light_every)
    print(f"== {os.path.basename(path)} · {r['rows']}줄 · {r['duration']:.1f}초 · 시간대 {r['tz']}")
    print(f"\n[1] 자동 투명화 켜짐 {len(r['on'])}번")
    for i, t in enumerate(r["on"]):
        o = r["off"][i] if i < len(r["off"]) else None
        print(f"   #{i + 1}  켬 {t:7.2f}s  끔 {o:7.2f}s" if o is not None else f"   #{i + 1}  켬 {t:7.2f}s  (끝까지 켜짐)")
    print(f"\n[2] 터널: 시작 {r['tunnel_on']} · 끝 {r['tunnel_off']}")
    print("    시각(s)  밤     터널   바깥보임   밝기(lux)")
    every = args.timeline_every
    nxt = 0.0
    for t, night, tun, fac, lux in r["timeline"]:
        if t + 1e-9 >= nxt:
            print(f"    {t:7.1f}  {night:5.2f}  {'예' if tun else '-':>4}   {fac:5.2f}     {lux:8.1f}")
            nxt += every
    print(f"\n[3] 미리 알림 지표 (큰 움직임 = 앞뒤 0.3초 평균 좌우 ≥ L 또는 제동 ≥ B m/s², 정점 = 최대의 95% 에 처음 닿은 때,")
    print(f"    시작 {args.pre:.0f}초 전~끝 {args.post:.0f}초 뒤 사이에 켜졌거나 시작 때 이미 켜져 있으면 '감지', 그 밖의 켜짐은 '헛켜짐',")
    print("    리드 = 정점 시각 - 켜진 시각(+ 면 정점보다 먼저, - 면 늦게))")
    print("    ※ 지금 감지기는 '예측'이 아니라 '감지'라, 리드 시간 = 문턱을 넘은 뒤 정점까지 남은 시간이다.")
    print("    L     B     큰움직임  감지율   정점전켜짐  리드중앙(s)  헛켜짐  분당헛켜짐")
    main = None
    for L, B in [(2.0, 2.5), (args.lat, args.brake), (3.0, 3.5)]:
        ev = find_events(r["ride"], L, B)
        a = anticipation(r["on"], r["off"], ev, r["duration"], args.pre, args.post)
        mark = " ←기본" if (L, B) == (args.lat, args.brake) else ""
        print(f"    {L:.1f}  {B:.1f}  {a['n']:8d}  {a['hit_rate']:6.2f}  {a['early_rate']:10.2f}  {a['lead_median']:+11.2f}  {len(a['false_alarms']):6d}  {a['fa_per_min']:10.2f}{mark}")
        if (L, B) == (args.lat, args.brake): main = (ev, a)
    if main:
        ev, a = main
        print(f"\n    기본(L={args.lat}, B={args.brake}) 큰 움직임 하나씩:")
        for e, lead in a["rows"]:
            ls = ("감지, 리드 %+.2fs" % lead) if lead is not None else "놓침"
            print(f"     {e['kind']:>2} {e['start']:6.2f}~{e['end']:6.2f}s 정점 {e['peak']:6.2f}s ({e.get('peak_ms2', 0):.1f} m/s²) → {ls}")
        if a["false_alarms"]: print(f"     헛켜짐 시각: {[round(x, 2) for x in a['false_alarms']]}")
    return r


# 합성 기록 기준(app RideReplayTest 와 같은 숫자여야 한다)
KOTLIN_ON = [12.96, 22.98, 31.68, 70.96]
KOTLIN_OFF = [18.62, 28.62, 35.8, 76.62]
KOTLIN_TUNNEL = ([43.2], [52.0])
KOTLIN_FACTOR = {0: 0.0, 10: 0.0, 20: 0.0, 30: 0.0, 40: 0.0, 50: 0.8997, 60: 0.4212, 70: 0.4251, 80: 0.9595}


def selftest(args):
    here = os.path.dirname(os.path.abspath(__file__))
    path = os.path.join(here, "..", "app", "src", "test", "resources", "replay", "synthetic.csv")
    r = report(path, args)
    ok = True
    def chk(name, got, want, tol):
        nonlocal ok
        good = len(got) == len(want) and all(abs(a - b) <= tol for a, b in zip(got, want))
        print(f"  {'OK ' if good else 'FAIL'} {name}: 파이썬 {[round(x, 2) for x in got]} / 앱(JVM) {want}")
        ok &= good
    print("\n[자체 시험] 앱 계산(RideReplayTest)과 비교")
    chk("투명화 켬", r["on"], KOTLIN_ON, 0.021)
    chk("투명화 끔", r["off"], KOTLIN_OFF, 0.021)
    chk("터널 시작", r["tunnel_on"], KOTLIN_TUNNEL[0], 0.021)
    chk("터널 끝", r["tunnel_off"], KOTLIN_TUNNEL[1], 0.021)
    fac = {}
    for t, _, _, f, _ in r["timeline"]:
        b = int(t // 10) * 10
        fac.setdefault(b, f)
    chk("바깥보임(10초마다)", [fac.get(k, -1) for k in sorted(KOTLIN_FACTOR)], [KOTLIN_FACTOR[k] for k in sorted(KOTLIN_FACTOR)], 0.002)
    ev = find_events(r["ride"], args.lat, args.brake)
    a = anticipation(r["on"], r["off"], ev, r["duration"], args.pre, args.post)
    good = a["n"] == 4 and a["hits"] == 4 and not a["false_alarms"]
    print(f"  {'OK ' if good else 'FAIL'} 합성 기록의 큰 움직임 4개(커브 3 + 급제동 1) 모두 감지, 헛켜짐 0: {a['n']}개 중 {a['hits']}개, 헛켜짐 {len(a['false_alarms'])} (리드 중앙 {a['lead_median']:+.2f}s)")
    ok &= good
    print("\n자체 시험", "통과" if ok else "실패")
    return 0 if ok else 1


def main():
    if hasattr(sys.stdout, "reconfigure"): sys.stdout.reconfigure(encoding="utf-8")
    p = argparse.ArgumentParser(description="RideDots 주행 기록 분석(앱과 같은 계산)")
    p.add_argument("csv", nargs="*", help="ride_*.csv 파일")
    p.add_argument("--selftest", action="store_true", help="합성 기록으로 앱(JVM) 결과와 같은지 확인")
    p.add_argument("--tz", help="시간대 id(기록 머리줄에 있으면 생략)")
    p.add_argument("--date", help="hour 열만 있을 때 쓸 날짜 YYYY-MM-DD (기본 2026-12-17)")
    p.add_argument("--cutoff", type=float, default=2.0, help="점 저역 필터 Hz(앱 설정 '부드러움'과 같게, 기본 2.0)")
    p.add_argument("--light-every", type=int, default=10, help="밝기 값을 몇 줄마다 넣을지(기본 10 = 0.2초)")
    p.add_argument("--lat", type=float, default=2.5, help="큰 움직임 좌우 기준 m/s² (기본 2.5)")
    p.add_argument("--brake", type=float, default=3.0, help="큰 움직임 제동 기준 m/s² (기본 3.0)")
    p.add_argument("--pre", type=float, default=3.0, help="큰 움직임 시작 몇 초 전까지의 켜짐을 '맞춤'으로 볼지(기본 3)")
    p.add_argument("--post", type=float, default=1.0, help="큰 움직임이 끝난 뒤 몇 초까지의 켜짐을 '늦은 감지'로 볼지(기본 1)")
    p.add_argument("--timeline-every", type=float, default=5.0, help="바깥 보임 시간표 간격 초(기본 5)")
    args = p.parse_args()
    if args.selftest: return selftest(args)
    if not args.csv: p.error("CSV 파일을 주거나 --selftest")
    for c in args.csv: report(c, args); print()
    return 0


if __name__ == "__main__":
    sys.exit(main())
