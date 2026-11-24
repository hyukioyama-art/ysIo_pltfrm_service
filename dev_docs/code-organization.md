# Code Organization Guidelines

## Goals
- Make relationship logic easy to find, change, and test.
- Keep domain interfaces stable while allowing implementations to evolve.

## Recommended package structure
### Domain (interfaces + models)
- `com.example.myapplication.domain.relationships` — `RelationType`, `Relation`, `RelationGraph`, `ObjectTypeFunctionRelation`
- `com.example.myapplication.domain.access` — `AccessLevel`, `AccessControlService`
- `com.example.myapplication.domain.nodes` — `UserNode`, `NodeStatus`
- `com.example.myapplication.domain.auth` — `AuthService`, `Credentials`, `AuthToken`
- `com.example.myapplication.domain.exclusion` — `AutoExclusionEngine`, `ReboundPolicy`

### Data / implementations
- `com.example.myapplication.data.relationships` — relationship graph + object/function relation registries
- `com.example.myapplication.data.access` — access-control service implementations
- `com.example.myapplication.data.exclusion` — auto-exclusion engine implementations
- `com.example.myapplication.data.auth` — auth adapters
- `com.example.myapplication.data.health` — health-check client

## Relationship implementations
- Store relationship graph implementations under `data.relationships`.
- Keep them focused: a graph stores edges; access logic belongs to `AccessControlService`.

## Backward compatibility rule
When moving a class that is widely used, prefer:
- update imports in app/test code, and
- (optionally) keep a `typealias` in the old package temporarily with `@Deprecated`.

## Current applied example
`InMemoryRelationGraph` moved to:
- `com.example.myapplication.data.relationships.InMemoryRelationGraph`

The temporary `@Deprecated typealias` shims (including `data.InMemoryRelationGraph`) were pruned after `v0.2.1` was tagged on `main`.

## When to remove compatibility aliases
- After at least one stable release that contains the new package.
- Once downstream consumers (if any) are migrated.
