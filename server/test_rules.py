#!/usr/bin/env python3
"""
Firestore 보안 규칙 실호출 테스트 (에뮬레이터 대신 실제 서버, 표준 라이브러리만).

  python3 -I server/test_rules.py

익명 계정 2개를 만들어 허용/거부 핵심 경우를 실제 REST 로 부르고, 끝나면 만든 문서와 계정을 모두 지운다.
API 키는 앱과 같은 공개 키(안드로이드 앱 제한)라서 앱과 같은 X-Android-* 머리글을 붙인다.
"""
import datetime as dt
import json
import os
import subprocess
import sys
import urllib.error
import urllib.request

PROJECT = "perceptive-bay-127207"
API_KEY = "AIzaSyC4KMeYiNfdNjNRj5OFvLpdlbwvGR6ZL0c"  # 공개값. 안드로이드 앱 제한·API 제한 걸림(docs/RESEARCH_SERVER.md)
ANDROID = {"X-Android-Package": "io.github.manaofacsha.ridedots",
           "X-Android-Cert": "FE028C3F72C104C1E610C9B116F873989C677866"}
DOCS = f"https://firestore.googleapis.com/v1/projects/{PROJECT}/databases/(default)/documents"


def call(method, url, body=None, token=None, extra=None):
    h = {"Content-Type": "application/json"}
    if token:
        h["Authorization"] = "Bearer " + token
    h.update(extra or {})
    req = urllib.request.Request(url, data=None if body is None else json.dumps(body).encode(), headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read() or b"{}")
        except ValueError:
            return e.code, {}


def fs_value(v):
    if v is None:
        return {"nullValue": None}
    if isinstance(v, bool):
        return {"booleanValue": v}
    if isinstance(v, int):
        return {"integerValue": str(v)}
    if isinstance(v, float):
        return {"doubleValue": v}
    return {"stringValue": str(v)}


def fields(d):
    return {"fields": {k: fs_value(v) for k, v in d.items()}}


def sign_up():
    s, r = call("POST", f"https://identitytoolkit.googleapis.com/v1/accounts:signUp?key={API_KEY}",
                {"returnSecureToken": True}, extra=ANDROID)
    assert s == 200, (s, r)
    return r["localId"], r["idToken"]


def create(path, doc_id, data, token):
    parent, coll = path.rsplit("/", 1) if "/" in path else ("", path)
    url = f"{DOCS}/{path}?documentId={doc_id}"
    return call("POST", url, fields(data), token)[0]


today = dt.datetime.now(dt.timezone.utc).date()
D = today.isoformat()
_y, _w, _ = today.isocalendar()
W = f"{_y}-W{_w:02d}"
DID = W.replace("-", "")


def week_ago(n):
    y, w, _ = (today - dt.timedelta(weeks=n)).isocalendar()
    return f"{y}-W{w:02d}"


def switch(state):
    """수집 스위치(서비스 계정 필요). 키가 없으면 건너뜀."""
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    return subprocess.run(["python3", "-I", os.path.join(root, "scripts", "export_research.py"), "--collection", state],
                          capture_output=True, text=True).returncode == 0


def consent(**over):
    c = {"schema": 1, "consent_ver": "1", "consent_date": D, "consent_ride": True, "consent_health": False,
         "consent_profile": False, "consent_overseas": True, "age19": True, "korea": True,
         "app_ver": "0.7.0", "android_major": 14}
    c.update(over)
    return c


def ride(**over):
    r = {"schema": 1, "app_ver": "0.7.0", "ride_seq": 1, "week": W, "weekday": 3, "time_band": 1,
         "duration_min": 25, "condition": "cues_on", "assignment": "manual", "preset": "default",
         "dot_size_dp": 14, "dot_count": 5, "opacity_pct": 60, "sensitivity_pct": 100,
         "auto_hide": False, "horizon": False, "settings_changed": False, "sensor_source": "linear+gravity",
         "sensor_stalls": 0, "end_reason": "user", "mean_acc": 0.31, "p95_acc": 0.9, "moving_fraction": 0.8,
         "visible_fraction": 0.95, "screen_off_min": 2, "msdv_lat": 1.2, "msdv_lon": 0.8,
         "lowfreq_energy": 0.004, "phone_pitch_med": 40, "dose_msdv": 2.1, "surveyed": True,
         "ride_type": "car_back", "screen_use": "video", "seat_dir": "forward", "survey_delay_min": 3}
    r.update(over)
    return r


results = []


def check(name, got, want_ok):
    ok = (200 <= got < 300) if want_ok else got in (403, 400, 409)
    results.append((ok, name, got))
    print(("PASS" if ok else "FAIL"), f"{name}: HTTP {got} (기대: {'허용' if want_ok else '거부'})")


def main():
    extra_tokens = []
    a_uid, a = sign_up()
    b_uid, b = sign_up()
    created = []  # (path, token)
    try:
        P = lambda uid: f"participants/{uid}"
        check("동의 전 탑승 쓰기", create(f"{P(a_uid)}/rides", f"{DID}-00", ride(), a), False)
        check("만 19세 확인 없는 동의", create("participants", a_uid, consent(age19=False), a), False)
        check("모르는 필드가 든 동의", create("participants", a_uid, dict(consent(), email="x@y.z"), a), False)
        check("남의 uid 로 동의", create("participants", b_uid, consent(), a), False)
        check("로그인 없이 동의", create("participants", a_uid, consent(), None), False)
        s = create("participants", a_uid, consent(), a); check("A 동의(건강 X)", s, True); created.append((P(a_uid), a))
        s = create(f"{P(a_uid)}/rides", f"{DID}-00", ride(), a); check("A 탑승 쓰기", s, True)
        created.append((f"{P(a_uid)}/rides/{DID}-00", a))
        check("같은 탑승 다시 쓰기(덮어쓰기)", create(f"{P(a_uid)}/rides", f"{DID}-00", ride(ride_seq=2), a), False)
        check("건강 동의 없이 멀미 점수", create(f"{P(a_uid)}/rides", f"{DID}-01", ride(misc_max=5), a), False)
        check("자유 텍스트 필드", create(f"{P(a_uid)}/rides", f"{DID}-01", ride(note="hello"), a), False)
        check("타입 틀림(문자 숫자)", create(f"{P(a_uid)}/rides", f"{DID}-01", ride(duration_min="25"), a), False)
        check("범위 밖(time_band 5)", create(f"{P(a_uid)}/rides", f"{DID}-01", ride(time_band=5), a), False)
        check("5분 단위 아닌 탑승 시간", create(f"{P(a_uid)}/rides", f"{DID}-01", ride(duration_min=23), a), False)
        check("정확한 날짜 필드", create(f"{P(a_uid)}/rides", f"{DID}-01", dict(ride(), date=D), a), False)
        check("허용값 밖(탈것)", create(f"{P(a_uid)}/rides", f"{DID}-01", ride(ride_type="plane"), a), False)
        check("문서 이름-주 불일치", create(f"{P(a_uid)}/rides", "2020W01-01", ride(), a), False)
        old = week_ago(9)
        check("9주 전 탑승", create(f"{P(a_uid)}/rides", old.replace("-", "") + "-01", ride(week=old), a), False)
        ok4 = week_ago(4)
        s = create(f"{P(a_uid)}/rides", ok4.replace("-", "") + "-00", ride(week=ok4), a); check("4주 전 탑승(오프라인 대기열)", s, True)
        created.append((f"{P(a_uid)}/rides/{ok4.replace('-', '')}-00", a))
        check("한 주 60건 초과(번호 60)", create(f"{P(a_uid)}/rides", f"{DID}-60", ride(), a), False)
        check("프로필(나이대) — 프로필 동의 없음", create(f"{P(a_uid)}/profile", "current", {"schema": 1, "age_band": "30s"}, a), False)
        # 읽기·목록·수정 금지
        check("자기 탑승 읽기", call("GET", f"{DOCS}/{P(a_uid)}/rides/{DID}-00", token=a)[0], False)
        check("자기 탑승 목록", call("GET", f"{DOCS}/{P(a_uid)}/rides", token=a)[0], False)
        check("자기 탑승 수정(PATCH)", call("PATCH", f"{DOCS}/{P(a_uid)}/rides/{DID}-00", fields(ride(ride_seq=9)), a)[0], False)
        check("참여자 목록 읽기", call("GET", f"{DOCS}/participants", token=a)[0], False)
        # 남의 데이터
        check("B 가 A 아래에 쓰기", create(f"{P(a_uid)}/rides", f"{DID}-02", ride(), b), False)
        check("1판 동의자가 2판 항목(점 모양) 보내기", create(f"{P(a_uid)}/rides", f"{DID}-03", ride(dot_style="depth"), a), False)
        check("1판·건강 동의 없이 한 번 누르기", create(f"{P(a_uid)}/rides", f"{DID}-03", ride(quick_feel=2), a), False)
        check("B 가 A 탑승 지우기", call("DELETE", f"{DOCS}/{P(a_uid)}/rides/{DID}-00", token=b)[0], False)
        # v0.15.0 간편 참여(3판): 건강 아닌 2판 항목은 허용, 건강 항목은 거부
        c_uid, c_tok = sign_up(); extra_tokens.append(c_tok)
        s = create("participants", c_uid, consent(consent_ver="3"), c_tok); check("C 간편 동의(3판)", s, True)
        created.append((P(c_uid), c_tok))
        s = create(f"{P(c_uid)}/rides", f"{DID}-00", ride(dot_style="depth", remedy="early"), c_tok); check("C 3판 점 모양·완화법 탑승", s, True)
        created.append((f"{P(c_uid)}/rides/{DID}-00", c_tok))
        check("C 3판 멀미 점수(건강 동의 없음)", create(f"{P(c_uid)}/rides", f"{DID}-01", ride(misc_max=5), c_tok), False)
        # 건강 동의한 B
        s = create("participants", b_uid, consent(consent_health=True, consent_profile=True, consent_ver="2"), b); check("B 동의(2판, 건강·프로필 O)", s, True)
        created.append((P(b_uid), b))
        s = create(f"{P(b_uid)}/rides", f"{DID}-00", ride(misc_max=6, misc_end=2, onset_min=12), b); check("B 멀미 점수 포함 탑승", s, True)
        created.append((f"{P(b_uid)}/rides/{DID}-00", b))
        s = create(f"{P(b_uid)}/rides", f"{DID}-01", ride(condition="cues_system", dot_style="depth", remedy="early", longest_use_min=10,
                                                         stopped_in_vehicle=True, quick_feel=2, weak_score=0.35), b)
        check("B 2판 항목(설문 없는 지표) 포함 탑승", s, True)
        created.append((f"{P(b_uid)}/rides/{DID}-01", b))
        check("허용값 밖(완화법)", create(f"{P(b_uid)}/rides", f"{DID}-02", ride(remedy="magic"), b), False)
        check("화면 사용 5분 단위 아님", create(f"{P(b_uid)}/rides", f"{DID}-02", ride(longest_use_min=7), b), False)
        check("짐작한 불편 0.7 초과", create(f"{P(b_uid)}/rides", f"{DID}-02", ride(weak_score=0.9), b), False)
        check("범위 밖(한 번 누르기 3)", create(f"{P(b_uid)}/rides", f"{DID}-02", ride(quick_feel=3), b), False)
        s = create(f"{P(b_uid)}/profile", "current", {"schema": 1, "age_band": "30s", "sex": "na",
                                                       "mssq_child": "0123tn012", "mssq_adult": "012300000", "migraine": "no"}, b)
        check("B 프로필", s, True); created.append((f"{P(b_uid)}/profile/current", b))
        check("프로필 MSSQ 형식 틀림", create(f"{P(b_uid)}/profile", "other", {"schema": 1, "mssq_child": "9999"}, b), False)
        # 삭제 요청 기록
        s = create("deletions", b_uid, {"schema": 1, "date": D, "deleted": 3}, b); check("B 삭제 요청 기록", s, True)
        check("삭제 요청 기록 지우기", call("DELETE", f"{DOCS}/deletions/{b_uid}", token=b)[0], False)
        check("남의 uid 로 삭제 요청 기록", create("deletions", a_uid, {"schema": 1, "date": D, "deleted": 0}, b), False)
        c_uid, c = sign_up()
        try:
            check("동의 없는 계정의 삭제 요청 기록(스팸)", create("deletions", c_uid, {"schema": 1, "date": D, "deleted": 0}, c), False)
        finally:
            call("POST", f"https://identitytoolkit.googleapis.com/v1/accounts:delete?key={API_KEY}", {"idToken": c}, extra=ANDROID)
        # 수집 스위치(서비스 계정 키가 있는 회장 맥에서만)
        if switch("close"):
            try:
                check("수집 닫힘: 탑승 쓰기", create(f"{P(b_uid)}/rides", f"{DID}-05", ride(), b), False)
                check("수집 닫힘: 새 동의", create("participants", a_uid + "x", consent(), a), False)
                s = call("DELETE", f"{DOCS}/{P(b_uid)}/rides/{DID}-00", token=b)[0]
                check("수집 닫힘: 지우기는 됨", s, True)
                created = [c2 for c2 in created if c2[0] != f"{P(b_uid)}/rides/{DID}-00"]
            finally:
                assert switch("open"), "수집 스위치를 다시 열지 못함 — export_research.py --collection open"
        else:
            print("(서비스 계정 키가 없어 수집 스위치 시험은 건너뜀)")
    finally:
        # 정리: 자기 문서 지우기(규칙상 허용) → 계정 삭제
        for path, tok in reversed(created):
            s, _ = call("DELETE", f"{DOCS}/{path}", token=tok)
            check(f"정리: 자기 문서 지우기 {path.split('/')[-1]}", s, True)
        for tok in [a, b] + extra_tokens:
            call("POST", f"https://identitytoolkit.googleapis.com/v1/accounts:delete?key={API_KEY}", {"idToken": tok}, extra=ANDROID)
        print(f"남은 테스트 흔적: deletions/{b_uid} 1건(규칙상 앱은 못 지움) → export_research.py --purge-test {b_uid} 로 지움")
        print("TEST_DELETION_UID=" + b_uid)
    bad = [r for r in results if not r[0]]
    print(f"\n{len(results) - len(bad)}/{len(results)} 통과")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
