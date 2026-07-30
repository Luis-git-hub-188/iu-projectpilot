# ProjectPilot

ProjectPilot ist ein webbasiertes Projekt- und Aufgabenmanagementsystem, das im Rahmen der IU-Fallstudie im Kurs **DLBITOWAWBI01 – Programmierung von Web-Anwendungen – webbasierte betriebliche Informationssysteme** entwickelt wurde.

Die Anwendung ermöglicht die rollen- und projektbezogene Verwaltung von Benutzerkonten, Projekten und Aufgaben. Die Daten werden persistent in einer dateibasierten H2-Datenbank gespeichert.

## Voraussetzungen

Für den Start werden benötigt:

- Java 21
- Maven

Die installierten Versionen können im Terminal überprüft werden:

```bash
java -version
mvn -version
```

## Anwendung starten

Öffne ein Terminal im Projektordner und führe folgenden Befehl aus:

```bash
mvn spring-boot:run
```

Beim ersten Start lädt Maven die benötigten Abhängigkeiten herunter. Dies kann einige Minuten dauern.

Nach dem erfolgreichen Start ist die Anwendung unter folgender Adresse erreichbar:

[http://localhost:8080](http://localhost:8080)

Die Anwendung kann im Terminal mit `Strg + C` beendet werden.

## Demo-Zugänge

| E-Mail | Passwort | Rolle |
|---|---|---|
| admin@example.com | admin123 | Administrator |
| pm@example.com | pm123 | Projektleiter |
| max@example.com | max123 | Mitarbeiter |
| anna@example.com | anna123 | Mitarbeiterin |

Die Demo-Konten werden beim ersten Start mit einer leeren Datenbank automatisch angelegt.

## Rollen und Funktionen

### Administrator

Administratoren können:

- Benutzerkonten anlegen und bearbeiten
- Rollen vergeben
- Benutzerkonten aktivieren und deaktivieren
- Projekte des eigenen Mandanten verwalten
- Aufgaben innerhalb der Projekte verwalten

### Projektleiter

Projektleiter können:

- Projekte anlegen
- von ihnen geleitete Projekte bearbeiten, archivieren und löschen
- einem Projekt mehrere Mitarbeitende zuordnen
- Aufgaben innerhalb ihrer Projekte verwalten
- den Projektfortschritt einsehen

### Mitarbeiter

Mitarbeitende können:

- ihnen zugeordnete Projekte aufrufen
- Aufgaben innerhalb ihrer Mitgliedsprojekte erstellen
- ihnen zugewiesene Aufgaben bearbeiten
- den Status ihrer zugewiesenen Aufgaben ändern

## Zentrale Funktionen

- Anmeldung und Abmeldung
- Benutzer- und Rollenverwaltung
- Projekte anlegen, bearbeiten, archivieren und löschen
- Mehrere Mitarbeitende einem Projekt zuordnen
- Aufgaben anlegen und bearbeiten
- Aufgabenstatus verwalten
- Projektfortschritt anhand erledigter Aufgaben berechnen
- Rollen- und projektbezogene Zugriffssteuerung
- Persistente Speicherung in einer H2-Dateidatenbank
- Vorbereitung einer logischen Mandantenzuordnung

## Technologie-Stack

- Java 21
- Spring Boot 3.2.5
- Vaadin 24.3.11
- Spring Security
- BCrypt
- Spring Data JPA
- Hibernate
- H2 im persistenten Dateimodus
- Maven
- JUnit 5
- Mockito

## Tests ausführen

Alle automatisierten Tests können mit folgendem Befehl ausgeführt werden:

```bash
mvn clean verify
```

Der aktuelle Projektstand umfasst insgesamt **62 automatisierte Tests**.

Die Tests prüfen unter anderem:

- Rollen- und Mandantenlogik
- Anmeldung und Abmeldung
- geschützte Seiten und die Spring-Security-Filterkette
- Projektsichtbarkeit und Direktzugriffsschutz
- Projektfortschritt
- Aufgabenanlage und Aufgabenberechtigungen
- Statusänderungen und Validierungen
- Benutzerverwaltung und Passwort-Hashing
- Start des Spring-Anwendungskontexts

Nach der Testausführung befinden sich die Testberichte im Verzeichnis:

```text
target/surefire-reports/
```

## Persistente Daten

ProjectPilot verwendet eine dateibasierte H2-Datenbank.

Beim ersten Start wird automatisch das Verzeichnis `data/` erzeugt. Darin werden die lokalen Anwendungsdaten gespeichert.

Der Ordner ist über die `.gitignore` vom Repository ausgeschlossen.

Zum Zurücksetzen der lokalen Demodaten:

1. Anwendung beenden.
2. Ordner `data/` löschen.
3. Anwendung erneut starten.

Beim nächsten Start werden die Datenbank und die Demo-Daten neu erstellt.

## Projektstruktur

```text
iu-projectpilot/
├── frontend/
│   ├── themes/
│   │   └── projectpilot/
│   └── index.html
├── src/
│   ├── main/
│   │   ├── java/
│   │   └── resources/
│   └── test/
│       └── java/
├── .gitignore
├── pom.xml
└── README.md
```

## Build erstellen

Ein vollständiger Maven-Build kann mit folgendem Befehl erstellt werden:

```bash
mvn clean package
```

Die erzeugte JAR-Datei befindet sich anschließend im Verzeichnis `target/`.
