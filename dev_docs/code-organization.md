# Code Organization Guidelines

## Goals
- Make relationship logic easy to find, change, and test.
- Keep domain interfaces stable while allowing implementations to evolve.

## Recommended package structure
### Domain (interfaces + models)
- `com.example.myapplication.domain.interfaces` — interfaces (currently consolidated in `ServiceInterfaces.kt`)
- `com.example.myapplication.domain.models` — data models and enums

### Data / implementations
- `com.example.myapplication.data` — service implementations
- `com.example.myapplication.data.relationships` — relationship graph implementations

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

A temporary deprecated `typealias` remains at:
- `com.example.myapplication.data.InMemoryRelationGraph`

## When to remove compatibility aliases
- After at least one stable release that contains the new package.
- Once downstream consumers (if any) are migrated.
