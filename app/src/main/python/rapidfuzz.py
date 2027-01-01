"""Pure-Python compatibility shim for syncedlyrics on Chaquopy Android.

RapidFuzz publishes native wheels which are not available for Chaquopy's Android
ABIs. syncedlyrics only uses fuzz.token_set_ratio, so a bounded stdlib
SequenceMatcher implementation is sufficient for provider candidate ranking.
"""
from difflib import SequenceMatcher


class _Fuzz:
    @staticmethod
    def token_set_ratio(left, right):
        left_tokens = set(str(left).lower().split())
        right_tokens = set(str(right).lower().split())
        if not left_tokens and not right_tokens:
            return 100.0
        common = left_tokens & right_tokens
        left_only = left_tokens - common
        right_only = right_tokens - common
        common_text = " ".join(sorted(common))
        left_text = " ".join(part for part in (common_text, " ".join(sorted(left_only))) if part)
        right_text = " ".join(part for part in (common_text, " ".join(sorted(right_only))) if part)
        return 100.0 * max(
            SequenceMatcher(None, common_text, left_text).ratio(),
            SequenceMatcher(None, common_text, right_text).ratio(),
            SequenceMatcher(None, left_text, right_text).ratio(),
        )


fuzz = _Fuzz()
