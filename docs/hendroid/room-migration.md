# ObjectBox → Room migration

Hendroid stores its collection in SQLite through [Room](https://developer.android.com/training/data-storage/room)
(Apache-2.0) instead of ObjectBox, whose native library is closed-source and can't ship on F-Droid.

## Design: keep upstream's shape

Upstream Hentoid keeps evolving on ObjectBox. To keep its changes easy to merge, the migration
keeps the existing API and changes what's under it:

| Upstream (ObjectBox) | Hendroid (Room) |
|---|---|
| `ObjectBoxDB` / `ObjectBoxDAO` | Same names and function signatures, SQL inside |
| `io.objectbox.relation.ToOne` / `ToMany` | `database/relation/ToOne.java` / `ToMany.java`: same API subset, loaded lazily |
| `QueryBuilder` / `QueryCondition` | `database/Query.kt`: `Table`, `Cond`, `Query` |
| `ObjectBoxLiveData` | `QueryLiveData` (Room's `InvalidationTracker`) |
| `ObjectBoxDataSource` | `QueryDataSource` (LIMIT / OFFSET) |
| `@Entity`, `@Id`, `@Index`, `@Transient` | Room `@Entity`, `@PrimaryKey`, `@ColumnInfo(index)`, `@Ignore` |
| `PropertyConverter` | `converters/PropertyConverter.java` (same contract) + `RoomConverters` |

Database classes are in `database/room/HentoidDatabase.kt`: `HentoidDatabase` (`hendroid.db`) and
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

- **Main-thread queries are allowed** (`allowMainThreadQueries()`), because ObjectBox allowed
  them and the app relies on it. Moving those calls off the main thread is a later task.
- **No data migration from ObjectBox.** Hentoid users get a new, empty database (new
  application ID) and bring their library in with the JSON / folder import. Users of the
  original Hendroid share the application ID; they need a "re-import your library" prompt (TODO).
- The DB-size warning (`Settings.maxDbSizeKb`, 4 GB) was an ObjectBox store limit. It still
  works as a size warning, but SQLite has no such hard limit.
- `MaintenanceDAO`'s "null field" queries filled properties added to old ObjectBox stores.
  With Room's non-null defaults they return nothing.
- Upstream bug kept as is: `deleteGroupItems` doesn't clear a group's cover when the group was
  just loaded from the database, because its cover relation isn't resolved yet (see `RoomDatabaseTest`).

## Tests

`app/src/test/.../dao/RoomDatabaseTest.kt` (Robolectric, in-memory database) covers relations,
cascading deletes, attribute reuse and cleanup, queue, search (full-text, attributes, sources,
favourites, sorting), groups, bookmarks, LiveData updates, paging and streaming.
`BookmarksTest` and `SearchViewModelTest` run on Room too.

```bash
bash gradlew :app:testDebugUnitTest --tests "me.devsaki.hentoid.dao.*"
```
