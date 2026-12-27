import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from main import cache_key, clean_title, valid_match

class LyricsEnginePolicyTests(unittest.TestCase):
    def test_release_noise_removed_but_version_kept(self):
        self.assertEqual(clean_title("Song (Official Video) [Lyrics]"), "Song")
        self.assertEqual(clean_title("Song (Acoustic Version)"), "Song (Acoustic Version)")
    def test_feature_suffix_removed(self):
        self.assertEqual(clean_title("Song feat. Guest Artist"), "Song")
    def test_cache_key_normalizes_metadata(self):
        self.assertEqual(cache_key("Song [Lyrics]", "Artist", 201), cache_key("song", "artist", 200))
    def test_cache_key_retains_duration_bucket(self):
        self.assertNotEqual(cache_key("Song", "Artist", 200), cache_key("Song", "Artist", 220))
    def test_wrong_recording_rejected(self):
        self.assertFalse(valid_match("Song", "Artist", 200, "Other", "Artist", 200.0))
        self.assertFalse(valid_match("Song", "Artist", 200, "Song", "Other", 200.0))
        self.assertFalse(valid_match("Song", "Artist", 200, "Song", "Artist", 230.0))
    def test_matching_recording_accepted(self):
        self.assertTrue(valid_match("Song", "Artist", 200, "Song", "Artist", 204.0))

if __name__ == "__main__": unittest.main()
