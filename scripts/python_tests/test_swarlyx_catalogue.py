import json
import pathlib
import sys
import unittest
import types

sys.modules.setdefault("ytmusicapi", types.SimpleNamespace(YTMusic=object))

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "app" / "src" / "main" / "python"))

import swarlyx_catalogue


class FakeYTMusic:
    def __init__(self, search=None, radio=None):
        self.search_result = search or []
        self.radio_result = radio or {"tracks": []}

    def search(self, query, filter, limit):
        return self.search_result

    def get_watch_playlist(self, videoId, limit):
        return self.radio_result


class SwarlyxCatalogueTests(unittest.TestCase):
    def test_normalizes_search_results_and_deduplicates(self):
        track = {"videoId": "abcdefghijk", "title": "Song", "artists": [{"name": "Artist", "id": "UCabc"}],
                 "thumbnails": [{"url": "https://img.example/art.jpg"}], "duration_seconds": 201}
        swarlyx_catalogue._client = FakeYTMusic(search=[track, track])
        result = json.loads(swarlyx_catalogue.search_songs("Song"))
        self.assertEqual(len(result["tracks"]), 1)
        self.assertEqual(result["tracks"][0]["duration_ms"], 201000)
        self.assertEqual(result["tracks"][0]["artist_name"], "Artist")

    def test_radio_requires_canonical_seed_and_normalizes_candidates(self):
        with self.assertRaises(ValueError):
            swarlyx_catalogue.radio_tracks("bad-id")
        swarlyx_catalogue._client = FakeYTMusic(radio={"tracks": [
            {"videoId": "abcdefghijk", "title": "Related", "artists": [{"name": "Artist"}]}
        ]})
        result = json.loads(swarlyx_catalogue.radio_tracks("abcdefghijk"))
        self.assertEqual(result["tracks"][0]["video_id"], "abcdefghijk")

    def test_rejects_non_youtube_ids_and_missing_titles(self):
        result = json.loads(swarlyx_catalogue._encode([
            {"videoId": "bad", "title": "Bad"},
            {"videoId": "abcdefghijl", "title": ""}
        ]))
        self.assertEqual(result["tracks"], [])

    def test_duration_parser(self):
        self.assertEqual(swarlyx_catalogue._duration_seconds("3:45"), 225)
        self.assertEqual(swarlyx_catalogue._duration_seconds("1:02:03"), 3723)
        self.assertIsNone(swarlyx_catalogue._duration_seconds("live"))


if __name__ == "__main__":
    unittest.main()
