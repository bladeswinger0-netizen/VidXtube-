# Bhavishya — shared local intelligence foundation

## Product role
Bhavishya is the shared intelligence layer of Srot × Infinity. It serves VidxLY and Swarlyx while each experience retains its own catalogue, candidate pool, navigation, playback mode, queue and autoplay rules.

## First implementation boundary
The first milestone is a pure Kotlin ranking engine in `:core:intelligence`. It receives an explicit preference snapshot and candidates already supplied by the calling experience, then returns a deterministic order and concise reason codes. It does not fetch content, create candidates, touch Media3, mutate either queue, or change the existing recommendation UI.

## Shared and separated signals
- Shared tag/interest affinity can inform both experiences.
- Video creator/channel affinity is scoped to VidxLY.
- Music artist affinity is scoped to Swarlyx.
- Recent/avoided media identities are scoped to their owning experience.
- Candidate surfaces are checked before ranking; a video item can never enter the music result set or vice versa.

## Privacy and control
Personalization is disabled by default. The engine accepts only an explicitly supplied aggregate snapshot. It does not read Room history, collect playback events, persist raw interactions, make network requests, infer mood, use viewing/listening duration, or upload a profile. Future profile construction and persistence require a separate, opt-in design review. Source relevance remains the ranking basis while personalization is disabled.

## Scoring and safety
Scores and affinity weights are finite and clamped. Avoided IDs are excluded. Recent IDs receive a visible penalty rather than being silently removed. Ties preserve provider order. Each ranked item carries reason codes so future UI can explain why it was surfaced.

## Next milestones
1. Add an explicit, opt-in local preference profile and profile reset/clear controls.
2. Add user-directed feedback signals (such as save, follow, not interested) with undo and retention boundaries.
3. Integrate ranking behind VidxLY and Swarlyx recommendation adapters without changing their queue or autoplay controllers.
4. Add deterministic evaluation fixtures and device-level acceptance before enabling personalization by default.

Bhavishya must not begin background tracking or mood inference. No changes in this milestone alter VidxLY or Swarlyx runtime behaviour.
