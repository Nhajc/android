# Music Map follow-up for refactor/database

PR #31 added Music Map on main. The rebase keeps its four tables in the
fresh Room v1 database and provides MusicMapDao through Hilt. The items
below are open for review.

## Conventions

- HomeMusicMapCard, VietnamMap and MusicListeningTracker use internal
  visibility. This module uses default public visibility for shared
  declarations and private for implementation details.
- MusicMapDao.kt declares MusicMapCache, MusicMapPreferenceRow,
  MusicMapEventRow and MusicMapProgressRow alongside the DAO. Other Room
  entities live in data/database/model and use the Entity suffix.
- MusicListeningTracker imports MusicPlaybackState from data/database.
  This serializable payload is shared with playback and has no Room
  annotations. Consider moving it to data/model.

## Integration with pending changes

- MusicMapRepository uses SessionDataStore.activeAccountId and withAccount.
  Both exist on this branch. The separate DataStore refactor moves them
  to AccountSession. Update the dependency when integrating that work.
- MusicListeningTracker reads PlaybackEntry.continuing. The pending queue
  changes remove that flag. MusicMapRepository.prepareTracking uses it to
  decide whether to reuse a saved listening event. Check that restoring a
  queue resumes the same event and replaying the song starts a new one.
