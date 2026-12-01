# Hogwart's-IT-support

Team Leader: Joey 
Team Members: Joey Jaurequi, Gabe Villalpando, Spencer Sani, Lukas Lynch


OVERVIEW:

This health app is a work-in-progress tool designed to log, track, and analyze physical wellness data. It allows users to enter health-related information, monitor their progress toward personal goals, and view their development over both short and long periods.



HOW IT WORKS:

Health data is read from and saved to the backend through IPCP; the frontend keeps only in-memory values while the application is open. The Home screen loads daily, current-week-to-date, and current-month-to-date summaries; weekly and monthly ranges issue one dated GET per day. Weeks begin Monday. Daily, weekly, and monthly screens show nutrition, fitness, sleep, and water data; weekly and monthly nutrition, steps, water, and sleep values are summed, while lap and mile times show averages. Missing backend values display as "No data". Daily values can be saved for their selected date. The Goals screen lists backend-provided named numeric goals and lets users add a goal or update a goal with the same exact name.

Sign-up and login normalize the username by trimming whitespace and converting it to lowercase, hash the username and password with SHA-256, and use the first 31 bits as the numeric ID. Sign-up sends that ID through the backend's empty-body PUT account-creation path; login sends it through LOGIN. The backend only stores and checks whether the ID exists, not the username or password. This is not secure password verification, has collision and offline-guessing risks, and changing a password changes the resulting ID. Account deletion is sent through the backend's empty-body DELETE path.


PROJECT STATUS:

This project is currently under development; features and functionality will continue to evolve as the team builds and integrates the different components of the application.


TOOLS:

This project uses C++, Java, and Json. As we continue to develop this list may expand


ARCHITECTURE: USER <-> UI <-> IPCP/Communication <-> Data Processing <-> Local Data Storage


JAVA GUI:

The JavaFX desktop UI, its FXML views, and Maven project are all in `src/GUI/`.
From the repository root, build and launch it with:

```shell
mvn -f src/GUI/pom.xml clean javafx:run
```

The Java modules target Java 25. Build the IPCP client and native test server from `src/IPCP/` with `make`; the Java compilation is pinned to the Java 25 API via `--release 25`.
