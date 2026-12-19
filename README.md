# Dictionary Data Management System

A Java Swing desktop app for looking up English words on Wiktionary, saving the results, and querying them offline. Built as the semester project for CSCI 370 (Software Engineering) at Queens College, Spring 2026.

## Features

- **Live word lookup:** fetches a word's Wiktionary page over HTTP and parses the HTML into structured fields: definition, part of speech, pronunciation, syllables, example sentence and etymology.
- **Local storage:** saved words are kept in a hash map and persisted to a pipe-delimited text file between sessions.
- **Offline queries:** search saved words by the time they were saved, or show every record, with no internet connection needed.
- **Word comparison:** compare two saved words side by side, field by field.
- **Recent searches:** see and reopen the words you looked up recently.
- **Accounts and roles:** `ADMIN`, `USER` and `GUEST` roles control what each person can do. Guests can search but not save.
- **Secure passwords:** passwords are hashed with PBKDF2-HMAC-SHA256 and a random salt per user. They are never stored in plain text.
- **Transaction log:** every action is appended to `transactions.log`, and admins can view it from the Admin panel.

## Requirements

- Java 17 or later (JDK)

## Build and run

From the repository root:

```
javac -encoding UTF-8 -d out src/*.java
java -cp out Main
```

Command-line options:

| Option | What it does |
|---|---|
| `--empty` | Start with no saved data |
| `--load <file>` | Pre-load words from a pipe-delimited text file |
| `--help` | Print usage and exit |

On first launch, the app creates an `admin` account and prints its password to the console once. Log in with it, then register your own accounts from the login screen.

## Project structure

```
src/
├── Main.java                  Entry point and command-line options
├── LoginGUI.java              Login and registration window
├── MainFrame.java             Main window with a tab per feature
├── SearchPanel.java           Live Wiktionary lookup
├── OfflineQueryPanel.java     Time-range queries on saved words
├── RecentSearchesPanel.java   Recent lookups
├── WordComparisonPanel.java   Side-by-side word comparison
├── AdminPanel.java            Transaction log and user summary (admins only)
├── WebFetcher.java            HTTP requests to Wiktionary
├── DictionaryParser.java      Parses Wiktionary HTML into WordData
├── WordData.java              One saved word
├── DataStorage.java           Hash-map storage and file persistence
├── User.java                  One account
├── UserManager.java           Accounts, password hashing and login
└── TransactionLog.java        Append-only action log
```

Runtime files (`storage.txt`, `users.txt`, `transactions.log`) are created next to where you run the app and are excluded from Git.
