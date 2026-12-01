#!/usr/bin/env python3
"""
RideDots 연구 데이터 내려받기 (회장 전용) → CSV 3개.

  python3 -I scripts/export_research.py                 # ~/RideDots-research/<날짜>/ 에 CSV 저장
  python3 -I scripts/export_research.py --out 폴더
  python3 -I scripts/export_research.py --delete-pid 1a2b3c4d   # 이메일·이슈로 받은 삭제 요청(참여 번호 앞 8자리)
  python3 -I scripts/export_research.py --purge-test <uid>      # 규칙 테스트가 남긴 deletions/<uid> 정리
  python3 -I scripts/export_research.py --collection close      # 수집 즉시 중단(새 문서 거절, 지우기는 계속 됨) / open 으로 다시

필요한 것
  - 서비스 계정 키: ~/.config/motion-cues/research-sa.json (저장소 밖. 절대 커밋하지 말 것. 권한 600)
    다른 곳이면 환경변수 RIDEDOTS_RESEARCH_SA 로 경로 지정.
  - python3 표준 라이브러리 + macOS 기본 openssl (서명용). pip 설치 필요 없음.

하는 일
  1) 삭제 요청 처리: deletions/{uid} 가 있는 참여자 아래에 남은 문서를 모두 지우고 그 요청 문서도 지운다(앱이 못 지운 것 정리).
     지운 참여 번호는 저장소 밖 ~/.config/motion-cues/research-withdrawn.txt 에 남겨(삭제 증빙), 예전 내려받기 CSV 에서도 그 행을 지운다.
  2) 1년 동안 새 기록이 없는 참여자(앱을 지운 경우 등)를 자동 삭제한다(처리방침 약속).
  3) 동의 문서가 있는 참여자만 CSV 로 저장(participants · profiles · rides). 건강 정보 동의가 없으면 건강 칸은 비운다. MSSQ-short 점수도 계산.
  4) 처리 기록(개인정보 처리 기록)을 ~/.config/motion-cues/research-export-log.csv 에 한 줄 남긴다.
서버 설명: docs/RESEARCH_SERVER.md
"""
import argparse
import base64
import csv
import datetime as dt
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

PROJECT = "perceptive-bay-127207"
BASE = f"https://firestore.googleapis.com/v1/projects/{PROJECT}/databases/(default)/documents"
KEY_PATH = os.environ.get("RIDEDOTS_RESEARCH_SA", os.path.expanduser("~/.config/motion-cues/research-sa.json"))
LOG_PATH = os.path.expanduser("~/.config/motion-cues/research-export-log.csv")
WITHDRAWN_PATH = os.path.expanduser("~/.config/motion-cues/research-withdrawn.txt")
OUT_BASE = os.path.expanduser("~/RideDots-research")
HEALTH_RIDE = ["misc_max", "misc_end", "onset_min"]
INACTIVE_DAYS = 365

PARTICIPANT_COLS = ["pid", "consent_ver", "consent_date", "consent_ride", "consent_health", "consent_profile",
                    "consent_overseas", "age19", "korea", "app_ver", "android_major"]
PROFILE_COLS = ["pid", "age_band", "sex", "mssq_child", "mssq_adult", "mssq_child_score", "mssq_adult_score",
                "mssq_total", "migraine"]
RIDE_COLS = ["pid", "ride_id", "ride_seq", "week", "weekday", "time_band", "duration_min", "condition", "assignment",
             "preset", "dot_size_dp", "dot_count", "opacity_pct", "sensitivity_pct", "auto_hide", "horizon",
             "settings_changed", "sensor_source", "sensor_stalls", "end_reason", "mean_acc", "p95_acc",
             "moving_fraction", "visible_fraction", "screen_off_min", "msdv_lat", "msdv_lon", "lowfreq_energy",
             "phone_pitch_med", "dose_msdv", "surveyed", "ride_type", "screen_use", "seat_dir", "survey_delay_min",
             "misc_max", "misc_end", "onset_min", "app_ver", "schema"]


def die(msg):
    print("오류:", msg, file=sys.stderr)
    sys.exit(1)


def b64url(b):
    return base64.urlsafe_b64encode(b).rstrip(b"=").decode()


def access_token():
    if not os.path.exists(KEY_PATH):
        die(f"서비스 계정 키가 없습니다: {KEY_PATH}  (docs/RESEARCH_SERVER.md '키 다시 만들기')")
    if os.stat(KEY_PATH).st_mode & 0o077:
        print(f"경고: {KEY_PATH} 를 다른 사용자가 읽을 수 있습니다. chmod 600 하세요.", file=sys.stderr)
    key = json.load(open(KEY_PATH))
    now = int(time.time())
    header = b64url(json.dumps({"alg": "RS256", "typ": "JWT"}).encode())
    claims = b64url(json.dumps({"iss": key["client_email"], "scope": "https://www.googleapis.com/auth/datastore",
                                "aud": "https://oauth2.googleapis.com/token", "iat": now, "exp": now + 1800}).encode())
    unsigned = f"{header}.{claims}".encode()
    # 개인 키는 디스크에 쓰지 않고 표준 입력으로만 openssl 에 넘긴다(서명할 내용은 공개값이라 임시 파일로).
    fd, msg = tempfile.mkstemp(prefix="rd-jwt-")
    try:
        with os.fdopen(fd, "wb") as f:
            f.write(unsigned)
        sig = subprocess.run(["openssl", "dgst", "-sha256", "-sign", "/dev/stdin", msg], input=key["private_key"].encode(),
                             capture_output=True, check=True).stdout
    finally:
        os.remove(msg)
    jwt = f"{header}.{claims}.{b64url(sig)}"
    body = urllib.parse.urlencode({"grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": jwt}).encode()
    with urllib.request.urlopen(urllib.request.Request("https://oauth2.googleapis.com/token", data=body), timeout=30) as r:
        return json.load(r)["access_token"]


class Api:
    def __init__(self, token):
        self.token = token
        self.reads = 0
        self.deletes = 0

    def call(self, method, url, body=None):
        req = urllib.request.Request(url, method=method, data=None if body is None else json.dumps(body).encode(),
                                     headers={"Authorization": "Bearer " + self.token, "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.loads(r.read() or b"{}")
        except urllib.error.HTTPError as e:
            die(f"{method} {url} → HTTP {e.code} {e.read()[:300]!r}")

    def list_docs(self, path, show_missing=False):
        """한 컬렉션의 문서(페이지 넘김). show_missing: 본문 없이 하위 컬렉션만 남은 문서도 포함."""
        token = ""
        while True:
            q = {"pageSize": 300}
            if token:
                q["pageToken"] = token
            if show_missing:
                q["showMissing"] = "true"
            r = self.call("GET", f"{BASE}/{path}?{urllib.parse.urlencode(q)}")
            for d in r.get("documents", []):
                self.reads += 1
                yield d
            token = r.get("nextPageToken")
            if not token:
                return

    def group(self, collection_id):
        """컬렉션 그룹(모든 참여자의 rides 등) 전체를 이름 순서로."""
        last = None
        while True:
            q = {"from": [{"collectionId": collection_id, "allDescendants": True}],
                 "orderBy": [{"field": {"fieldPath": "__name__"}, "direction": "ASCENDING"}], "limit": 300}
            if last:
                q["startAt"] = {"values": [{"referenceValue": last}], "before": False}
            rows = self.call("POST", f"{BASE}:runQuery", {"structuredQuery": q})
            docs = [x["document"] for x in rows if "document" in x]
            for d in docs:
                self.reads += 1
                yield d
            if len(docs) < 300:
                return
            last = docs[-1]["name"]

    def delete(self, name):
        self.call("DELETE", f"https://firestore.googleapis.com/v1/{name}")
        self.deletes += 1


def value(v):
    if "nullValue" in v:
        return ""
    if "booleanValue" in v:
        return "1" if v["booleanValue"] else "0"
    if "integerValue" in v:
        return v["integerValue"]
    if "doubleValue" in v:
        return repr(round(v["doubleValue"], 4))
    return v.get("stringValue", "")


def flat(doc):
    return {k: value(v) for k, v in doc.get("fields", {}).items()}


def pid_of(name):
    # .../documents/participants/{uid}/...
    parts = name.split("/documents/")[1].split("/")
    return parts[1] if parts[0] in ("participants", "deletions") else ""


def mssq_score(s):
    """MSSQ-short 한 부분(어릴 때/최근 10년) 원점수 = 합 × 9 / (9 − 안 타 봄 개수) (Golding 2006). n(무응답)도 빼고 계산."""
    if not s or len(s) != 9:
        return ""
    vals = [int(c) for c in s if c in "0123"]
    if not vals:
        return ""
    return f"{sum(vals) * 9 / len(vals):.2f}"


def purge_uid(api, uid):
    """이 참여자의 서버 문서를 모두 지운다(탑승·프로필·동의·삭제 요청). 지운 문서 수."""
    n = 0
    for sub in ("rides", "profile"):
        for d in api.list_docs(f"participants/{uid}/{sub}"):
            api.delete(d["name"]); n += 1
    api.delete(f"projects/{PROJECT}/databases/(default)/documents/participants/{uid}"); n += 1
    api.delete(f"projects/{PROJECT}/databases/(default)/documents/deletions/{uid}")
    return n


def withdrawn_add(uids, why):
    os.makedirs(os.path.dirname(WITHDRAWN_PATH), exist_ok=True)
    with open(WITHDRAWN_PATH, "a", encoding="utf-8") as f:
        for u in uids:
            f.write(f"{u}\t{dt.date.today().isoformat()}\t{why}\n")
    os.chmod(WITHDRAWN_PATH, 0o600)


def withdrawn_all():
    if not os.path.exists(WITHDRAWN_PATH):
        return set()
    return {line.split("\t")[0] for line in open(WITHDRAWN_PATH, encoding="utf-8") if line.strip()}


def scrub_old_exports(gone):
    """예전에 내려받은 CSV 에서 철회·삭제된 참여자 행을 지운다(철회 = 사본까지 삭제)."""
    if not gone or not os.path.isdir(OUT_BASE):
        return 0
    removed = 0
    for root, _, files in os.walk(OUT_BASE):
        for fn in files:
            if not fn.endswith(".csv"):
                continue
            p = os.path.join(root, fn)
            with open(p, encoding="utf-8-sig", newline="") as f:
                rd = csv.DictReader(f)
                cols = rd.fieldnames
                rows = list(rd)
            keep = [r for r in rows if r.get("pid") not in gone]
            if cols and len(keep) != len(rows):
                removed += len(rows) - len(keep)
                write_csv(p, list(cols), keep)
    return removed


def week_start(w):
    """'2026-W49' → 그 주 월요일 날짜"""
    try:
        y, n = w.split("-W")
        return dt.date.fromisocalendar(int(y), int(n), 1)
    except (ValueError, AttributeError):
        return None


def write_csv(path, cols, rows):
    with open(path, "w", newline="", encoding="utf-8-sig") as f:  # utf-8-sig: 엑셀에서 한글이 안 깨지게
        w = csv.DictWriter(f, fieldnames=cols, extrasaction="ignore")
        w.writeheader()
        for r in rows:
            w.writerow(r)


def log_line(action, detail):
    new = not os.path.exists(LOG_PATH)
    os.makedirs(os.path.dirname(LOG_PATH), exist_ok=True)
    with open(LOG_PATH, "a", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        if new:
            w.writerow(["when", "action", "detail", "purpose"])
        w.writerow([dt.datetime.now().isoformat(timespec="seconds"), action, detail, "멀미 연구 분석(동의 받은 개인정보, 가명)"])
    os.chmod(LOG_PATH, 0o600)


def main():
    ap = argparse.ArgumentParser(description="RideDots 연구 데이터 내려받기")
    ap.add_argument("--out", help="CSV 를 저장할 폴더")
    ap.add_argument("--delete-pid", help="이 참여 번호(앞 8자리 이상)의 서버 기록을 모두 지움")
    ap.add_argument("--purge-test", nargs="+", help="테스트가 남긴 deletions/<uid> 와 그 아래 문서를 지움")
    ap.add_argument("--no-export", action="store_true", help="삭제 처리만 하고 CSV 는 만들지 않음")
    ap.add_argument("--collection", choices=["open", "close", "status"], help="수집 스위치(config/collection)")
    a = ap.parse_args()
    api = Api(access_token())

    if a.collection:
        url = f"{BASE}/config/collection"
        if a.collection != "status":
            api.call("PATCH", url, {"fields": {"open": {"booleanValue": a.collection == "open"},
                                               "changed": {"stringValue": dt.date.today().isoformat()}}})
            log_line("collection_" + a.collection, "수집 스위치 변경")
        r = api.call("GET", url)
        print("수집 스위치:", "열림(새 기록 받음)" if r.get("fields", {}).get("open", {}).get("booleanValue") else "닫힘(새 기록 거절, 지우기는 됨)")
        return

    if a.purge_test:
        for uid in a.purge_test:
            purge_uid(api, uid)
        print(f"테스트 흔적 {len(a.purge_test)}명 정리 완료")
        return

    # 1) 삭제 요청 처리
    deletions = [pid_of(d["name"]) for d in api.list_docs("deletions")]
    purged = 0
    for uid in deletions:
        purged += purge_uid(api, uid)  # 지울 게 없으면 '없는 문서 지우기'라 무해
    if deletions:
        withdrawn_add(deletions, "철회")
    if a.delete_pid:
        pre = a.delete_pid.strip().lower()
        if len(pre) < 8:
            die("참여 번호는 앞 8자리 이상 주세요")
        hits = [pid_of(d["name"]) for d in api.list_docs("participants", show_missing=True)
                if pid_of(d["name"]).lower().startswith(pre)]
        if len(hits) != 1:
            die(f"참여 번호 '{pre}' 에 맞는 참여자가 {len(hits)}명입니다(1명이어야 지움).")
        n = purge_uid(api, hits[0])
        withdrawn_add([hits[0]], "삭제 요청")
        log_line("delete_request", f"pid {hits[0][:8]}… 문서 {n}건 삭제")
        print(f"참여자 {hits[0][:8]}… 기록을 지웠습니다(문서 {n}건 삭제 요청).")
    if deletions:
        log_line("purge_withdrawn", f"철회자 {len(deletions)}명 남은 문서 정리")

    if a.no_export:
        print(f"삭제 처리 끝. 읽기 {api.reads} · 지우기 {api.deletes}")
        return

    # 2) 내려받기 — 동의 문서가 있는 참여자만(레드팀: 동의 없는 탑승·프로필은 내보내지 않음)
    gone = set(deletions) | withdrawn_all()
    parts = []
    for d in api.list_docs("participants"):
        uid = pid_of(d["name"])
        if uid in gone:
            continue
        parts.append(dict(flat(d), pid=uid))
    consent = {p["pid"]: p for p in parts}
    profiles = []
    for d in api.group("profile"):
        uid = pid_of(d["name"])
        if uid in gone or uid not in consent:
            continue
        r = dict(flat(d), pid=uid)
        if consent[uid].get("consent_health") != "1":
            r["migraine"] = ""
        r["mssq_child_score"] = mssq_score(r.get("mssq_child"))
        r["mssq_adult_score"] = mssq_score(r.get("mssq_adult"))
        if r["mssq_child_score"] and r["mssq_adult_score"]:
            r["mssq_total"] = f"{float(r['mssq_child_score']) + float(r['mssq_adult_score']):.2f}"
        profiles.append(r)
    rides = []
    for d in api.group("rides"):
        uid = pid_of(d["name"])
        if uid in gone or uid not in consent:
            continue
        r = dict(flat(d), pid=uid, ride_id=d["name"].rsplit("/", 1)[1])
        if consent[uid].get("consent_health") != "1":
            for k in HEALTH_RIDE:
                r[k] = ""
        rides.append(r)
    rides.sort(key=lambda r: (r["pid"], int(r.get("ride_seq") or 0)))

    # 3) 1년 동안 새 기록이 없는 참여자 자동 삭제(앱을 지워 스스로 못 지우는 경우 대비 — 처리방침 약속)
    today = dt.date.today()
    last = {}
    for p in parts:
        try:
            last[p["pid"]] = dt.date.fromisoformat(p.get("consent_date", ""))
        except ValueError:
            last[p["pid"]] = today
    for r in rides:
        ws = week_start(r.get("week"))
        if ws and ws > last.get(r["pid"], ws - dt.timedelta(days=1)):
            last[r["pid"]] = ws
    stale = [u for u, d0 in last.items() if (today - d0).days > INACTIVE_DAYS]
    for uid in stale:
        purge_uid(api, uid)
    if stale:
        withdrawn_add(stale, "1년 활동 없음")
        log_line("purge_inactive", f"1년 활동 없는 참여자 {len(stale)}명 삭제")
        gone |= set(stale)
        parts = [p for p in parts if p["pid"] not in gone]
        profiles = [p for p in profiles if p["pid"] not in gone]
        rides = [r for r in rides if r["pid"] not in gone]
    scrubbed = scrub_old_exports(gone)

    out = a.out or os.path.join(OUT_BASE, dt.date.today().isoformat())
    if not os.path.isdir(out):
        os.makedirs(out)
        os.chmod(out, 0o700)
    write_csv(os.path.join(out, "participants.csv"), PARTICIPANT_COLS, parts)
    write_csv(os.path.join(out, "profiles.csv"), PROFILE_COLS, profiles)
    write_csv(os.path.join(out, "rides.csv"), RIDE_COLS, rides)
    log_line("export", f"참여자 {len(parts)} · 프로필 {len(profiles)} · 탑승 {len(rides)} → {out}")
    print(f"저장: {out}")
    print(f"  participants.csv {len(parts)}명 · profiles.csv {len(profiles)}건 · rides.csv {len(rides)}건")
    print(f"  철회 정리 {len(deletions)}명(문서 {purged}건 확인) · 1년 활동 없음 삭제 {len(stale)}명 · 예전 CSV 에서 지운 행 {scrubbed}개")
    print(f"  서버 읽기 {api.reads}회 · 지우기 {api.deletes}회 (무료 한도: 하루 읽기 5만·삭제 2만)")
    print("  주의: 이 폴더는 건강 관련 가명정보입니다. 클라우드 동기화 폴더·메신저로 옮기지 마세요.")


if __name__ == "__main__":
    main()
