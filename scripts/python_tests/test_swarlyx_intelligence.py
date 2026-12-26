import json
import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "app" / "src" / "main" / "python"))

import swarlyx_intelligence


class SwarlyxIntelligenceTests(unittest.TestCase):
    def test_prefers_learned_genre_and_artist(self):
        profile = {"genres": {"synthpop": 1.0}, "artists": {"artist-a": 1.0}}
        candidates = [
            {"id": "track-a", "artist_id": "artist-a", "genres": ["synthpop"]},
            {"id": "track-b", "artist_id": "artist-b", "genres": ["metal"]},
        ]
        result = json.loads(swarlyx_intelligence.rank_candidates(
            json.dumps(profile), json.dumps(candidates)))
        self.assertEqual(result[0]["item"]["id"], "track-a")

    def test_excludes_explicitly_avoided_items(self):
        result = json.loads(swarlyx_intelligence.rank_candidates(
            json.dumps({"avoid": ["blocked"]}),
            json.dumps([{"id": "blocked"}, {"id": "allowed"}])))
        self.assertEqual([row["item"]["id"] for row in result], ["allowed"])

    def test_recent_repeat_receives_penalty(self):
        profile = {"recently_played": ["recent"]}
        candidates = [{"id": "recent"}, {"id": "fresh"}]
        result = json.loads(swarlyx_intelligence.rank_candidates(
            json.dumps(profile), json.dumps(candidates)))
        self.assertEqual(result[0]["item"]["id"], "fresh")

    def test_invalid_shapes_fail_closed(self):
        with self.assertRaises(ValueError):
            swarlyx_intelligence.rank_candidates("[]", "[]")


if __name__ == "__main__":
    unittest.main()
