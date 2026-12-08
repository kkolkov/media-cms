import base64
import json
import os
import time
import urllib.request
import urllib.error

base = os.getenv("BASE_URL", "http://localhost:8082")
admin = ("admin", os.getenv("ADMIN_PASSWORD", "admin12345"))
reader = ("reader_" + str(time.time_ns()), "password123")


def request(method, path, data=None, user=None, expected=200):
    headers = {}
    if data is not None:
        headers["Content-Type"] = "application/json"
    if user:
        token = base64.b64encode((user[0] + ":" + user[1]).encode()).decode()
        headers["Authorization"] = "Basic " + token
    body = json.dumps(data).encode() if data is not None else None
    req = urllib.request.Request(base + path, data=body, headers=headers, method=method)
    try:
        response = urllib.request.urlopen(req)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        text = response.read().decode()
        assert response.status == expected, (method, path, response.status, text)
    print(method, path, expected)
    return json.loads(text) if text else None


request("POST", "/api/auth/register", {"username": reader[0], "password": reader[1]}, expected=201)
request("GET", "/api/auth/me", user=reader)
request("GET", "/api/auth/me", user=(reader[0], "wrong"), expected=401)
items = [
    {"type": "ARTICLE", "title": "Java", "text": "Hello", "author": "Ivan", "publicationDate": "2026-11-24"},
    {"type": "VIDEO", "title": "Video", "url": "https://example.com/video", "duration": 120},
    {"type": "PODCAST", "title": "Podcast", "url": "https://example.com/audio", "episodes": ["First", "Second"]},
]
request("POST", "/api/content", items[0], expected=401)
request("POST", "/api/content", items[0], user=reader, expected=403)
ids = []
try:
    for item in items:
        created = request("POST", "/api/content", item, admin, 201)
        content_id = created["id"]
        ids.append(content_id)
        path = "/api/content/" + str(content_id)
        assert request("GET", path)["title"] == item["title"]
        item["title"] += " updated"
        request("PUT", path, item, admin)
        assert request("GET", path)["title"] == item["title"]
        assert request("POST", path + "/views")["views"] == 1
        assert request("POST", path + "/views")["views"] == 2
        assert request("GET", path + "/views")["views"] == 2
    request("GET", "/api/content")
    top = request("GET", "/api/stats/top")
    assert len(top) <= 10
    assert top, "Ranking is empty"
    assert all(top[i]["views"] >= top[i + 1]["views"] for i in range(len(top) - 1))
finally:
    for content_id in ids:
        path = "/api/content/" + str(content_id)
        request("DELETE", path, user=admin, expected=204)
        request("GET", path, expected=404)
print("Demo passed")
