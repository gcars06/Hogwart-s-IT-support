# Hogwart's-IT-support

Team Leader: Joey 
Team Members: Joey Jaurequi, Gabe Villalpando, Spencer Sani, Lukas Lynch


OVERVIEW:

This health app is a work-in-progress tool designed to log, track, and analyze physical wellness data. It allows users to enter health-related information, monitor their progress toward personal goals, and view their development over both short and long periods.



HOW IT WORKS:

Health data is read from the backend through IPCP and is not persisted by the frontend. The Home screen loads daily, weekly and monthly current information. Weeks begin Monday. Daily, weekly, and monthly screens show the current progress towards the respective catagory of data. The data supported is calories, steps, protiend, calories, sleep, carbs, fat, water, lab and mile times. Sign-up and login normalize the username by hashing the username and password with SHA-256, and use the first 31 bits as the numeric ID. Sign-up sends that ID through the backend's empty-body PUT account-creation path; login sends it through LOGIN. The backend only stores and checks whether the ID exists, not the username or password. 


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
