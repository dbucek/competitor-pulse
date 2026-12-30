# CLAUDE.md

Small Vaadin app that collects competitors' posts through Apify. See README.md for what it does and how it is run.

## Stack

The same as Contiplano, in one Gradle module: Java 25, Spring Boot, Vaadin Flow (free components only), EclipseStore
(no relational database), Spring Security, JUnit 5. Do not add other libraries without asking first.

## Rules

- `model` – plain classes. `store` – EclipseStore. `apify` – the only code that talks to Apify. `service` – all logic
  and every change of data. `view` – Vaadin pages, which only call services.
- Nothing is saved by itself: change data inside `Store.locked` and call `Store.save` on each changed object or list.
  A changed collection inside a stored object is saved only when replaced by a new one (see `Source.addKnownLinks`).
- Persisted classes must not be records. New fields are null in older data: give them a default in the getter. Do not
  rename or remove fields or enum constants.
- Every Apify run costs money: tests must never call it, and a change to a run's input needs a look at its price.
- A failed or unclear result must show up on the link in Settings, never disappear silently.
- Endpoints that are not Vaadin views are refused to everybody unless allowed in `SecurityConfig`.
