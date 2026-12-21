# ObjectBox → Room migration

Tankobon stores its collection in SQLite through [Room](https://developer.android.com/training/data-storage/room)
(Apache-2.0) instead of ObjectBox, whose native library is closed-source and can't ship on F-Droid.

## Design: keep upstream's shape

Upstream Hentoid keeps evolving on ObjectBox. To keep its changes easy to merge, the migration
keeps the existing API and changes what's under it:

| Upstream (ObjectBox) | Tankobon (Room) |
|---|---|
| `ObjectBoxDB` / `ObjectBoxDAO` | Same names and function signatures, SQL inside |
| `io.objectbox.relation.ToOne` / `ToMany` | `database/relation/ToOne.java` / `ToMany.java`: same API subset, loaded lazily |
| `QueryBuilder` / `QueryCondition` | `database/Query.kt`: `Table`, `Cond`, `Query` |
| `ObjectBoxLiveData` | `QueryLiveData` (Room's `InvalidationTracker`) |
| `ObjectBoxDataSource` | `QueryDataSource` (LIMIT / OFFSET) |
| `@Entity`, `@Id`, `@Index`, `@Transient` | Room `@Entity`, `@PrimaryKey`, `@ColumnInfo(index)`, `@Ignore` |
| `PropertyConverter` | `converters/PropertyConverter.java` (same contract) + `RoomConverters` |

Database classes are in `database/room/HentoidDatabase.kt`: `HentoidDatabase` (`tankobon.db`) and
`DuplicatesDatabase` (`duplicates.db`). The schemas are exported to `app/schemas/`. **Commit
them, and write a Room `Migration` whenever an entity changes**: unlike ObjectBox, Room doesn't
migrate schemas by itself.

### Relations

- ToOne: an indexed `xId` column (`dbXId` in Kotlin) plus an `@Ignore` `ToOne` wrapper.
  Storing the owner also stores a new (id 0) target, as ObjectBox did.
- ToMany backlinks (`Content.imageFiles`, `Content.chapters`, `Group.items`, …): storing the owner
  sets or clears the target's foreign key, as ObjectBox did. Targets are never deleted implicitly.
- Many-to-many `Content.attributes` / `Attribute.contents`: join table `content_attribute`.

### SQL conventions

- Case-insensitive matching uses `COLLATE NOCASE` / `LIKE`, so ASCII only. ObjectBox's
  case-insensitive mode covered more of Unicode; titles in other scripts match case-sensitively.
- `oneOf` with an empty list matches nothing; `notOneOf` with an empty list matches everything,
  as with ObjectBox.
- Every `ORDER BY` ends with the id, so results come in a stable order.
- LiveData and paged lists observe the query's main table only, as ObjectBox did.

### Renamed columns

`order` is an SQL keyword. The `order` properties of `Chapter`, `Group`, `GroupItem` and
`SiteBookmark` are stored as `orderIndex`; the Kotlin property name is unchanged.

## Known limitations / follow-ups

- **Main-thread queries are allowed** (`allowMainThreadQueries()`). Explicit DAO calls have
  been moved to `Dispatchers.IO`, but relations are still loaded lazily on first access, as
  with ObjectBox, and the UI reads some of them on the main thread. Debug builds log those
  call sites (`MainThreadQueryLogger`). See roadmap phase 5.
- **No data migration from ObjectBox.** The ObjectBox files can't be read anymore. Hentoid users
  get a new, empty database (new application ID) and bring their library in with the folder import.
  Users of Hendroid do the same (Tankobon has its own application ID). The rebuild prompt
  below only concerns installs of Tankobon's own early ObjectBox builds.
- The DB-size warning (`Settings.maxDbSizeKb`, 4 GB) was an ObjectBox store limit. It still
  works as a size warning, but SQLite has no such hard limit.
- `MaintenanceDAO`'s "null field" queries filled properties added to old ObjectBox stores.
  With Room's non-null defaults they return nothing.
- Upstream bug kept as is: `deleteGroupItems` doesn't clear a group's cover when the group was
  just loaded from the database, because its cover relation isn't resolved yet (see `RoomDatabaseTest`).

## Library rebuild for users of the ObjectBox versions

`database/LegacyDatabase.kt` detects the old store (`files/objectbox/**/data.mdb`) once, and
records which storage locations were configured then (main, second, external folder).

- `LibraryActivity` asks to rebuild each of these locations, one after the other, with the existing
  refresh dialog (`LibRefreshDialogFragment`, `rebuild = true` => groups are restored too).
  Queue, bookmarks and renaming rules come back from the main folder's backup JSON files.
  "Later" shows a reminder in the top alert banner; "Don't rebuild" (confirmed) gives up.
- While the main folder isn't rebuilt, `groups.json`, `queue.json`, `bookmarks.json` and
  `rules.json` are **not written**, so that the empty database can't overwrite the only copy of
  that data. The external library isn't auto-refreshed until it's rebuilt.
- A location is done when its import worker completes (or when it holds no book). The old
  ObjectBox files are deleted once every location is done, or when the user gives up.
- What can't come back: anything that was only in the old database and never written to the
  books' JSON files or the backup JSON files (search history, for instance).

## Tests

`app/src/test/.../dao/RoomDatabaseTest.kt` (Robolectric, in-memory database) covers relations,
cascading deletes, attribute reuse and cleanup, queue, search (full-text, attributes, sources,
favourites, sorting), groups, bookmarks, LiveData updates, paging and streaming.
`BookmarksTest` and `SearchViewModelTest` run on Room too. `LegacyDatabaseTest` covers the
rebuild state machine and the JSON write guard.

```bash
bash gradlew :app:testDebugUnitTest --tests "me.devsaki.hentoid.dao.*"
```
