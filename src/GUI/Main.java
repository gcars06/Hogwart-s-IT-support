package GUI;

/**
 * Starts the Hogwarts IT Support JavaFX application and manages its main screens.
 *
 * <p>This class loads FXML views, routes navigation actions, scales each view to fit
 * the window, and keeps the selected measurement system reflected in the settings
 * page's units menu.
 * @author Gabriel Villalpando
 */


import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;


public class Main extends Application {
    // The FXML files share this fixed canvas size for consistent layout and scaling.
    private static final String LOGIN_VIEW = "login_page.fxml";
    private static final String SIGNUP_VIEW = "signup_page.fxml";
    private static final String HOME_VIEW = "BaseUISoruce.fxml";
    private static final String GOALS_VIEW = "GoalsOverview.fxml";
    private static final List<String> DEFAULT_GOAL_NAMES = List.of(
            "Steps", "Calories", "Protein", "Carbohydrates", "Fat",
            "Water", "Lap Time", "Mile Time", "Sleep");
    private static final double DESIGN_WIDTH = 1920.0;
    private static final double DESIGN_HEIGHT = 1080.0;
    private static final double BODY_FONT_SIZE = 18.0;
    private static final double TITLE_FONT_SIZE = 30.0;
    private static final double INPUT_WIDTH = 420.0;
    private static final double INPUT_HEIGHT = 52.0;
    private static final double BUTTON_WIDTH = 220.0;
    private static final double BUTTON_HEIGHT = 56.0;
    private static final byte IPCP_VERSION = 1;
    private static final byte IPCP_GET = 0;
    private static final byte IPCP_PUT = 1;
    private static final byte IPCP_DELETE = 3;
    private static final byte IPCP_LOGIN = 4;
    private static final byte IPCP_LOGOUT = 5;
    private static final int IPCP_OK = 0;
    private static final int IPCP_OK_NO_CONTENT = 1;
    private static final int IPCP_REQUEST_SIZE = 10;
    private static final Path REQUEST_PIPE = Path.of("/tmp/com.hogwarts.health.req");
    private static final Path RESPONSE_PIPE = Path.of("/tmp/com.hogwarts.health.res");
    private static final int MAX_RESPONSE_BODY_BYTES = 1_048_576;
    // Keys written by earlier versions; remove them so they are not retained locally.
    private static final String[] ZERO_DEFAULT_KEYS = {
        "current.daily.steps", "current.daily.water",
        "current.daily.calories", "current.daily.sleep",
        "daily.steps", "weekly.steps", "monthly.steps",
        "daily.water", "weekly.water", "monthly.water",
        "daily.calories", "weekly.calories", "monthly.calories",
        "daily.sleep", "weekly.sleep", "monthly.sleep"
    };
    private static DataOutputStream backendOutput;
    private static DataInputStream backendInput;

    // Shared application state and references used while switching JavaFX views.
    private Stage window;
    private StackPane responsiveRoot;
    private Scale contentScale;
    private String currentView = LOGIN_VIEW;
    private String previousView = LOGIN_VIEW;
    private long dataLoadGeneration;
    private int userId;
    private UnitSystem unitSystem = UnitSystem.METRIC;

    // Injected by FXML: this menu displays the selected measurement system.
    @FXML
    private Menu unitsMenu;

    // Login and sign-up controls.
    @FXML private TextField loginUsernameField;
    @FXML private PasswordField loginPasswordField;
    @FXML private Label loginErrorLabel;
    @FXML private Button loginSubmitButton;
    @FXML private Button loginSignupButton;
    @FXML private TextField signupUsernameField;
    @FXML private PasswordField signupPasswordField;
    @FXML private PasswordField signupConfirmPasswordField;
    @FXML private Label signupStatusLabel;
    @FXML private Button signupCreateAccountButton;

    // Injected by FXML: displays the current date on the home view.
    @FXML
    private TitledPane dateTitlePane;

    // Settings controls.
    @FXML private Label settingsStatusLabel;
    @FXML private Button settingsDeleteAccountButton;

    // Daily health-data entry controls and status.
    @FXML private TextField dailyStepsField;
    @FXML private TextField dailyCaloriesField;
    @FXML private TextField dailyProteinField;
    @FXML private TextField dailyCarbsField;
    @FXML private TextField dailyFatField;
    @FXML private TextField dailyWaterField;
    @FXML private TextField dailyLapTimeField;
    @FXML private TextField dailyMileTimeField;
    @FXML private TextField dailySleepField;
    @FXML private Label dailyStatusLabel;
    @FXML private Button dailySaveButton;
    @FXML private Label goalsDataStatusLabel;
    @FXML private VBox dailyGoalsEditor;
    @FXML private VBox weeklyGoalsEditor;
    @FXML private VBox monthlyGoalsEditor;
    @FXML private Button goalsSaveButton;
    private final Map<String, TextField> goalValueFields = new LinkedHashMap<>();

    // Home and period summary labels.

    @FXML private Label homeDataStatusLabel;
    @FXML private Label periodOverviewStatusLabel;
    @FXML private Label dailyStepsValueLabel;
    @FXML private Label dailyProteinValueLabel;
    @FXML private Label dailyCaloriesValueLabel;
    @FXML private Label dailySleepValueLabel;
    @FXML private Label dailyDetailsLabel;
    @FXML private Label weeklyStepsValueLabel;
    @FXML private Label weeklyProteinValueLabel;
    @FXML private Label weeklyCaloriesValueLabel;
    @FXML private Label weeklySleepValueLabel;
    @FXML private Label weeklyDetailsLabel;
    @FXML private Label monthlyStepsValueLabel;
    @FXML private Label monthlyProteinValueLabel;
    @FXML private Label monthlyCaloriesValueLabel;
    @FXML private Label monthlySleepValueLabel;
    @FXML private Label monthlyDetailsLabel;

    // Weekly and monthly summary value flows.
    @FXML private TextFlow weeklyStepsSummaryFlow;
    @FXML private TextFlow weeklyCaloriesSummaryFlow;
    @FXML private TextFlow weeklyProteinSummaryFlow;
    @FXML private TextFlow weeklyCarbsSummaryFlow;
    @FXML private TextFlow weeklyFatSummaryFlow;
    @FXML private TextFlow weeklyWaterSummaryFlow;
    @FXML private TextFlow weeklyLapTimeSummaryFlow;
    @FXML private TextFlow weeklyMileTimeSummaryFlow;
    @FXML private TextFlow weeklySleepSummaryFlow;
    @FXML private TextFlow monthlyStepsSummaryFlow;
    @FXML private TextFlow monthlyCaloriesSummaryFlow;
    @FXML private TextFlow monthlyProteinSummaryFlow;
    @FXML private TextFlow monthlyCarbsSummaryFlow;
    @FXML private TextFlow monthlyFatSummaryFlow;
    @FXML private TextFlow monthlyWaterSummaryFlow;
    @FXML private TextFlow monthlyLapTimeSummaryFlow;
    @FXML private TextFlow monthlyMileTimeSummaryFlow;
    @FXML private TextFlow monthlySleepSummaryFlow;

    /** Measurement system selected in Settings. */
    private enum UnitSystem {
        METRIC,
        IMPERIAL
    }

    private record DailyMetrics(
            LocalDate date,
            Double steps,
            Double calories,
            Double protein,
            Double carbs,
            Double fat,
            Double water,
            Double lapTimeSeconds,
            Double mileTimeSeconds,
            Double sleepHours) {}

    private record PeriodMetrics(
            Double steps,
            Double calories,
            Double protein,
            Double carbs,
            Double fat,
            Double water,
            Double lapTimeSeconds,
            Double mileTimeSeconds,
            Double sleepHours) {}

    private record DashboardMetrics(
            PeriodMetrics daily, PeriodMetrics weekly, PeriodMetrics monthly) {}

    private record LoadedViewData(
            DashboardMetrics dashboard, PeriodMetrics period, List<GoalEntry> goals) {}

    private record GoalEntry(String name, double value) {}

    /** Enters through the lifecycle launcher so the backend is started first. */
    public static void main(String[] args) {
        Launcher.launch(args);
    }

    /** Removes account credentials and health data saved by older frontend versions. */
    @Override
    public void init() throws BackingStoreException {
        Preferences localData = Preferences.userNodeForPackage(Main.class);
        if (localData.nodeExists("accounts")) {
            localData.node("accounts").removeNode();
        }
        for (String key : ZERO_DEFAULT_KEYS) {
            localData.remove(key);
        }
        localData.flush();
    }

    /**
     * Creates the main window, installs the responsive scene container, and loads Login.
     *
     * @param primaryStage JavaFX's primary application window
     * @throws IOException if the initial FXML view cannot be loaded
     */
    @Override
    public void start(Stage primaryStage) throws IOException {
        window = primaryStage;
        responsiveRoot = new StackPane();
        Scene scene = new Scene(responsiveRoot, 1280.0, 720.0);
        // Recalculate the uniform scale whenever the window area changes.
        responsiveRoot.widthProperty().addListener((observable, oldWidth, newWidth) -> scaleContent());
        responsiveRoot.heightProperty().addListener((observable, oldHeight, newHeight) -> scaleContent());
        window.setScene(scene);
        window.setTitle("Hogwarts IT Support");
        setResponsiveView(loadView(LOGIN_VIEW));
        window.show();
    }

    /** Routes a navigation menu item or button to its corresponding FXML view. */
    @FXML
    private void navigate(ActionEvent event) {
        if (userId == 0) {
            setLoginStatus("Log in before opening the application.");
            return;
        }

        // Menu items and buttons can both trigger navigation.
        Object source = event.getSource();
        String label = switch (source) {
            case MenuItem menuItem -> menuItem.getText();
            case Button button -> button.getText();
            default -> throw new IllegalArgumentException(
                    "Navigation requires a MenuItem or Button.");
        };

        // Translate the visible navigation label into the matching FXML resource.
        String view = switch (label) {
            case "Home" -> HOME_VIEW;
            case "Daily" -> "DailyOverview.fxml";
            case "Weekly" -> "WeeklyOverview.fxml";
            case "Monthly" -> "MonthlyOverview.fxml";
            case "Goals" -> GOALS_VIEW;
            case "Settings" -> "health_app_settings_page.fxml";
            default -> throw new IllegalArgumentException(
                    "No scene is configured for navigation label: " + label);
        };

        showView(view);
    }

    /**
     * Loads and displays a view while recording the prior view for Settings cancellation.
     *
     * @param view FXML resource name to display
     */
    private void showView(String view) {
        try {
            setResponsiveView(loadView(view));
            if (!view.equals(currentView)) {
                previousView = currentView;
                currentView = view;
            }
            long generation = ++dataLoadGeneration;
            if (userId != 0) {
                loadBackendData(view, generation);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to load scene: " + view, e);
        }
    }

    /** Returns from Settings to the view that was open before Settings. */
    @FXML
    private void cancelSettings() {
        showView(previousView);
    }

    /** Deletes the active backend account using a user-ID-only request. */
    @FXML
    private void deleteAccount() {
        int id = userId;
        if (id == 0) {
            if (settingsStatusLabel != null) {
                settingsStatusLabel.setText("No authenticated backend account is available.");
            }
            return;
        }

        settingsDeleteAccountButton.setDisable(true);
        settingsStatusLabel.setText("Deleting account...");
        Task<Void> deleteTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                sendAccountRequest(IPCP_DELETE, id);
                return null;
            }
        };
        deleteTask.setOnSucceeded(event -> logout());
        deleteTask.setOnFailed(event -> {
            settingsDeleteAccountButton.setDisable(false);
            Throwable failure = deleteTask.getException();
            settingsStatusLabel.setText(failure == null || failure.getMessage() == null
                    ? "Account deletion failed."
                    : failure.getMessage());
        });

        Thread worker = new Thread(deleteTask, "account-deletion");
        worker.setDaemon(true);
        worker.start();
    }

    /** Seeds default goals for accounts that do not have any saved goals. */
    private void initializeDefaultGoalsAndOpenHome() {
        int activeUserId = userId;
        loginErrorLabel.setText("Loading your saved goals...");
        Task<Void> goalsTask = new Task<>() {
            @Override
            protected Void call() throws IOException {
                List<GoalEntry> goals = fetchBackendGoals(activeUserId, LocalDate.now());
                if (goals.isEmpty()) {
                    for (String name : DEFAULT_GOAL_NAMES) {
                        JSONObject body = new JSONObject().put("goal",
                                new JSONObject().put("name", name).put("value", 0));
                        sendIpcpRequest(IPCP_PUT, activeUserId, body);
                    }
                }
                return null;
            }
        };
        goalsTask.setOnSucceeded(event -> {
            setLoginFormDisabled(false);
            showView(HOME_VIEW);
        });
        goalsTask.setOnFailed(event -> {
            Throwable failure = goalsTask.getException();
            String message = failure == null || failure.getMessage() == null
                    ? "Could not check your saved goals."
                    : "Could not check your saved goals: " + failure.getMessage();
            logout();
            setLoginFormDisabled(false);
            setLoginStatus(message);
        });

        Thread worker = new Thread(goalsTask, "goal-initialization");
        worker.setDaemon(true);
        worker.start();
    }

    /** Clears the active account and returns to the login form. */
    private void logout() {
        if (userId == 0) {
            return;
        }

        int id = userId;
        userId = 0;
        showView(LOGIN_VIEW);
        setLoginStatus("");
        Task<Void> logoutTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                sendAccountRequest(IPCP_LOGOUT, id);
                return null;
            }
        };
        logoutTask.setOnFailed(event -> {
            Throwable failure = logoutTask.getException();
            setLoginStatus(failure == null || failure.getMessage() == null
                    ? "Backend logout failed."
                    : failure.getMessage());
        });
        Thread worker = new Thread(logoutTask, "account-logout");
        worker.setDaemon(true);
        worker.start();
    }

    /** Sizes a view on the shared design canvas and installs its scale transform. */
    private void setResponsiveView(Parent view) {
        if (!(view instanceof Region region)) {
            throw new IllegalArgumentException("Scene root must be a resizable layout region.");
        }

        // Enforce the shared design size before applying uniform scaling.
        region.setMinSize(DESIGN_WIDTH, DESIGN_HEIGHT);
        region.setPrefSize(DESIGN_WIDTH, DESIGN_HEIGHT);
        region.setMaxSize(DESIGN_WIDTH, DESIGN_HEIGHT);

        // Scale around the canvas center to preserve proportions.
        contentScale = new Scale(1.0, 1.0, DESIGN_WIDTH / 2.0, DESIGN_HEIGHT / 2.0);
        view.getTransforms().setAll(contentScale);
        responsiveRoot.getChildren().setAll(view);
        scaleContent();
    }

    /** Recalculates the uniform scale to fit the design canvas inside the window. */
    private void scaleContent() {
        // Wait until the window and shared scale transform have valid sizes.
        if (contentScale == null || responsiveRoot.getWidth() <= 0.0
                || responsiveRoot.getHeight() <= 0.0) {
            return;
        }

        // Fit the design canvas without stretching it.
        double scale = Math.min(
                responsiveRoot.getWidth() / DESIGN_WIDTH,
                responsiveRoot.getHeight() / DESIGN_HEIGHT);
        contentScale.setX(scale);
        contentScale.setY(scale);
    }

    /** Handles selection of Imperial units in the Settings menu. */
    @FXML
    private void changeImp(ActionEvent event) {
        setUnitSystem(UnitSystem.IMPERIAL);
    }

    /** Handles selection of Metric units in the Settings menu. */
    @FXML
    private void changeMet(ActionEvent event) {
        setUnitSystem(UnitSystem.METRIC);
    }

    /** Stores the selected unit system and synchronizes its menu label. */
    private void setUnitSystem(UnitSystem unitSystem) {
        this.unitSystem = unitSystem;
        // Keep the settings menu label synchronized with the selected unit system.
        if (unitsMenu != null) {
            unitsMenu.setText(unitSystem == UnitSystem.METRIC ? "Metric" : "Imperial");
        }
    }

    /** Initializes controller state after the current FXML view injects its fields. */
    @FXML
    private void initialize() {
        // FXML calls this after injecting its fields.
        setUnitSystem(unitSystem);
        updateDateTitle();
    }

    /** Displays today's date when the current FXML view includes the date pane. */
    private void updateDateTitle() {
        // Update the date only when the home view has provided the target pane.
        if (dateTitlePane != null) {
            String currentDate = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d, yyyy"));
            dateTitlePane.setText("Date: " + currentDate);
        }
    }

    /**
     * Loads an FXML resource using this controller and initializes its editable inputs.
     *
     * @param resource FXML resource name relative to this class
     * @return the loaded view root
     * @throws IOException if the FXML resource cannot be read or loaded
     */
    private Parent loadView(String resource) throws IOException {
        // Resolve FXML relative to this Java controller and reject missing resources.
        var location = Main.class.getResource(resource);
        if (location == null) {
            throw new IllegalArgumentException("Scene resource not found: " + resource);
        }

        // Reuse this controller so navigation and injected fields remain connected.
        FXMLLoader loader = new FXMLLoader(location);
        loader.setController(this);
        Parent view = loader.load();
        applyConsistentSizing(view);
        if (!LOGIN_VIEW.equals(resource) && !SIGNUP_VIEW.equals(resource)) {
            installLogoutButton(view);
        }
        if (LOGIN_VIEW.equals(resource)) {
            initializeLoginInputs();
        } else if (SIGNUP_VIEW.equals(resource)) {
            initializeSignupInputs();
        } else if ("DailyOverview.fxml".equals(resource)) {
            initializeDailyFields();
        } else if (GOALS_VIEW.equals(resource)) {
            initializeGoalsView();
        }
        return view;
    }

    /** Adds a logout action to the top-right of each authenticated screen's menu bar. */
    private void installLogoutButton(Parent view) {
        if (!(view instanceof VBox screen) || screen.getChildren().isEmpty()
                || !(screen.getChildren().get(0) instanceof MenuBar menuBar)) {
            throw new IllegalStateException("Authenticated screen is missing its menu bar.");
        }

        Button logoutButton = new Button("Log out");
        logoutButton.setFont(Font.font(BODY_FONT_SIZE));
        logoutButton.setMinSize(BUTTON_WIDTH, BUTTON_HEIGHT);
        logoutButton.setPrefSize(BUTTON_WIDTH, BUTTON_HEIGHT);
        logoutButton.setOnAction(event -> logout());

        int menuIndex = screen.getChildren().indexOf(menuBar);
        screen.getChildren().remove(menuIndex);
        HBox toolbar = new HBox(menuBar, logoutButton);
        toolbar.setAlignment(Pos.CENTER_RIGHT);
        toolbar.setPrefWidth(DESIGN_WIDTH);
        menuBar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(menuBar, Priority.ALWAYS);
        screen.getChildren().add(menuIndex, toolbar);
    }

    private static void applyConsistentSizing(Parent root) {
        ArrayDeque<Node> pending = new ArrayDeque<>();
        pending.add(root);
        while (!pending.isEmpty()) {
            Node node = pending.removeFirst();
            if (node instanceof Parent parent) {
                pending.addAll(parent.getChildrenUnmodifiable());
            }

            if (node instanceof MenuBar menuBar) {
                menuBar.setPrefHeight(BUTTON_HEIGHT);
                menuBar.setStyle("-fx-font-size: 18px;");
                menuBar.getMenus().forEach(Main::styleMenu);
            } else if (node instanceof TitledPane titledPane) {
                titledPane.setFont(Font.font(20.0));
            } else if (node instanceof Label label) {
                label.setFont(Font.font(labelFontSize(label)));
            } else if (node instanceof Text text) {
                text.setFont(Font.font(text.getText() != null
                        && text.getText().endsWith("Overview")
                        ? TITLE_FONT_SIZE : 20.0));
            } else if (node instanceof TextInputControl input) {
                input.setFont(Font.font(BODY_FONT_SIZE));
                input.setMinSize(INPUT_WIDTH, INPUT_HEIGHT);
                input.setPrefSize(INPUT_WIDTH, INPUT_HEIGHT);
                input.setMaxWidth(INPUT_WIDTH);
            } else if (node instanceof Button button) {
                button.setFont(Font.font(BODY_FONT_SIZE));
                button.setMinSize(BUTTON_WIDTH, BUTTON_HEIGHT);
                button.setPrefSize(BUTTON_WIDTH, BUTTON_HEIGHT);
            } else if (node instanceof CheckBox checkBox) {
                checkBox.setFont(Font.font(BODY_FONT_SIZE));
            } else if (node instanceof Labeled labeled) {
                labeled.setFont(Font.font(BODY_FONT_SIZE));
            }
        }
    }

    private static double labelFontSize(Label label) {
        String text = label.getText();
        if ("Settings".equals(text) || "Health App Login".equals(text)) {
            return TITLE_FONT_SIZE;
        }
        if (label.getId() != null && label.getId().endsWith("Value")) {
            return 22.0;
        }
        if (label.getId() != null && label.getId().endsWith("StatusLabel")) {
            return 16.0;
        }
        return BODY_FONT_SIZE;
    }

    private static void styleMenu(Menu menu) {
        menu.setStyle("-fx-font-size: 18px;");
        for (MenuItem item : menu.getItems()) {
            item.setStyle("-fx-font-size: 18px;");
            if (item instanceof Menu nestedMenu) {
                styleMenu(nestedMenu);
            }
        }
    }

    /** Connects the login controls after their FXML fields have been injected. */
    private void initializeLoginInputs() {
        if (loginUsernameField == null || loginPasswordField == null || loginErrorLabel == null
                || loginSubmitButton == null || loginSignupButton == null) {
            throw new IllegalStateException("A login form control is missing.");
        }
        loginErrorLabel.setDisable(false);
        loginErrorLabel.setText("");
        loginSubmitButton.setOnAction(event -> login());
        loginSignupButton.setOnAction(event -> showView(SIGNUP_VIEW));
        loginUsernameField.setOnAction(event -> login());
        loginPasswordField.setOnAction(event -> login());
    }

    private void initializeSignupInputs() {
        if (signupUsernameField == null || signupPasswordField == null
                || signupConfirmPasswordField == null || signupStatusLabel == null
                || signupCreateAccountButton == null) {
            throw new IllegalStateException("A sign-up form control is missing.");
        }
        signupStatusLabel.setText("");
        signupCreateAccountButton.setOnAction(event -> createAccount());
        signupUsernameField.setOnAction(event -> signupPasswordField.requestFocus());
        signupPasswordField.setOnAction(event -> signupConfirmPasswordField.requestFocus());
        signupConfirmPasswordField.setOnAction(event -> createAccount());
    }

    @FXML
    private void returnToLogin() {
        showView(LOGIN_VIEW);
    }

    /** Derives the numeric backend ID from credentials and verifies that ID with LOGIN. */
    private void login() {
        String username = loginUsernameField.getText().trim();
        char[] password = loginPasswordField.getText().toCharArray();
        if (username.isEmpty() || password.length == 0) {
            Arrays.fill(password, '\0');
            setLoginStatus("Enter both a username and password.");
            return;
        }

        loginUsernameField.clear();
        loginPasswordField.clear();
        setLoginFormDisabled(true);
        loginErrorLabel.setText("Signing in...");
        Task<Integer> loginTask = new Task<>() {
            @Override
            protected Integer call() throws IOException {
                int requestedUserId;
                try {
                    requestedUserId = deriveUserId(username, password);
                } catch (NoSuchAlgorithmException e) {
                    throw new IOException("Unable to derive the account ID.", e);
                } finally {
                    Arrays.fill(password, '\0');
                }
                sendAccountRequest(IPCP_LOGIN, requestedUserId);
                return requestedUserId;
            }
        };
        loginTask.setOnSucceeded(event -> {
            userId = loginTask.getValue();
            initializeDefaultGoalsAndOpenHome();
        });
        loginTask.setOnFailed(event -> {
            Arrays.fill(password, '\0');
            setLoginFormDisabled(false);
            Throwable failure = loginTask.getException();
            setLoginStatus(failure == null
                    ? "Login failed."
                    : failure.getMessage() == null ? "Login failed." : failure.getMessage());
        });

        Thread worker = new Thread(loginTask, "account-login");
        worker.setDaemon(true);
        worker.start();
    }

    private void createAccount() {
        String username = signupUsernameField.getText().trim();
        char[] password = signupPasswordField.getText().toCharArray();
        char[] confirmation = signupConfirmPasswordField.getText().toCharArray();
        if (username.isEmpty() || password.length == 0) {
            Arrays.fill(password, '\0');
            Arrays.fill(confirmation, '\0');
            setSignupStatus("Enter a username and password.");
            return;
        }
        if (!Arrays.equals(password, confirmation)) {
            Arrays.fill(password, '\0');
            Arrays.fill(confirmation, '\0');
            setSignupStatus("Passwords do not match.");
            return;
        }

        signupUsernameField.clear();
        signupPasswordField.clear();
        signupConfirmPasswordField.clear();
        setSignupFormDisabled(true);
        signupStatusLabel.setText("Creating account...");
        Task<Void> createTask = new Task<>() {
            @Override
            protected Void call() throws IOException {
                int requestedUserId;
                try {
                    requestedUserId = deriveUserId(username, password);
                } catch (NoSuchAlgorithmException e) {
                    throw new IOException("Unable to derive the account ID.", e);
                } finally {
                    Arrays.fill(password, '\0');
                    Arrays.fill(confirmation, '\0');
                }
                sendAccountRequest(IPCP_PUT, requestedUserId);
                return null;
            }
        };
        createTask.setOnSucceeded(event -> {
            setSignupFormDisabled(false);
            showView(LOGIN_VIEW);
            setLoginStatus("Account created. You can now log in.");
        });
        createTask.setOnFailed(event -> {
            Arrays.fill(password, '\0');
            Arrays.fill(confirmation, '\0');
            setSignupFormDisabled(false);
            Throwable failure = createTask.getException();
            setSignupStatus(failure == null || failure.getMessage() == null
                    ? "Account creation failed."
                    : failure.getMessage());
        });

        Thread worker = new Thread(createTask, "account-creation");
        worker.setDaemon(true);
        worker.start();
    }

    private static int deriveUserId(String username, char[] password)
            throws NoSuchAlgorithmException {
        byte[] usernameBytes = username.trim().toLowerCase(Locale.ROOT)
                .getBytes(StandardCharsets.UTF_8);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        ByteBuffer encodedPassword = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password));
        try {
            digest.update(ByteBuffer.allocate(Integer.BYTES)
                    .putInt(usernameBytes.length).array());
            digest.update(usernameBytes);
            digest.update(ByteBuffer.allocate(Integer.BYTES)
                    .putInt(encodedPassword.remaining()).array());
            digest.update(encodedPassword);

            byte[] hash = digest.digest();
            try {
                int id = ByteBuffer.wrap(hash).getInt() & Integer.MAX_VALUE;
                return id == 0 ? 1 : id;
            } finally {
                Arrays.fill(hash, (byte) 0);
            }
        } finally {
            Arrays.fill(usernameBytes, (byte) 0);
            if (encodedPassword.hasArray()) {
                Arrays.fill(encodedPassword.array(), (byte) 0);
            }
        }
    }

    /** Enables or disables the username/password controls during a login request. */
    private void setLoginFormDisabled(boolean disabled) {
        loginUsernameField.setDisable(disabled);
        loginPasswordField.setDisable(disabled);
        loginSubmitButton.setDisable(disabled);
        loginSignupButton.setDisable(disabled);
    }

    private void setSignupFormDisabled(boolean disabled) {
        signupUsernameField.setDisable(disabled);
        signupPasswordField.setDisable(disabled);
        signupConfirmPasswordField.setDisable(disabled);
        signupCreateAccountButton.setDisable(disabled);
    }

    private void loadBackendData(String view, long generation) {
        boolean dashboard = HOME_VIEW.equals(view);
        boolean daily = "DailyOverview.fxml".equals(view);
        boolean weekly = "WeeklyOverview.fxml".equals(view);
        boolean monthly = "MonthlyOverview.fxml".equals(view);
        boolean goalsView = GOALS_VIEW.equals(view);
        if (!dashboard && !daily && !weekly && !monthly && !goalsView) {
            return;
        }

        int activeUserId = userId;
        LocalDate today = LocalDate.now();
        setViewMetricsMessage(view, "Loading...");
        setDataStatus(view, "Loading data from backend...");
        Task<LoadedViewData> dataTask = new Task<>() {
            @Override
            protected LoadedViewData call() throws IOException {
                if (goalsView) {
                    return new LoadedViewData(
                            null, null, fetchBackendGoals(activeUserId, today));
                }
                if (dashboard) {
                    return new LoadedViewData(
                            fetchDashboardMetrics(activeUserId, today), null, null);
                }
                PeriodMetrics period;
                if (daily) {
                    period = summarize(
                            List.of(fetchDailyMetrics(activeUserId, today)), today, today);
                } else if (weekly) {
                    LocalDate weekStart = today.with(
                            TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    period = fetchPeriodMetrics(activeUserId, weekStart, today);
                } else {
                    period = fetchPeriodMetrics(
                            activeUserId, today.withDayOfMonth(1), today);
                }
                return new LoadedViewData(null, period, null);
            }
        };
        dataTask.setOnSucceeded(event -> {
            if (generation != dataLoadGeneration || !view.equals(currentView)) {
                return;
            }
            if (dashboard) {
                displayDashboardMetrics(dataTask.getValue().dashboard(), today);
            } else if (goalsView) {
                displayBackendGoals(dataTask.getValue().goals());
            } else {
                displayPeriodMetrics(view, dataTask.getValue().period(), today);
            }
        });
        dataTask.setOnFailed(event -> {
            if (generation != dataLoadGeneration || !view.equals(currentView)) {
                return;
            }
            Throwable failure = dataTask.getException();
            String message = failure == null || failure.getMessage() == null
                    ? "Backend data request failed."
                    : "Unable to load backend data: " + failure.getMessage();
            setViewMetricsMessage(view, "Unavailable");
            setDataStatus(view, message);
        });

        Thread worker = new Thread(dataTask, "health-data-load");
        worker.setDaemon(true);
        worker.start();
    }

    private void setViewMetricsMessage(String view, String message) {
        if (HOME_VIEW.equals(view)) {
            setLabelText(dailyStepsValueLabel, message);
            setLabelText(dailyCaloriesValueLabel, message);
            setLabelText(dailySleepValueLabel, message);
            setLabelText(dailyProteinValueLabel, message);
            setLabelText(dailyDetailsLabel, message);
            setLabelText(weeklyStepsValueLabel, message);
            setLabelText(weeklyCaloriesValueLabel, message);
            setLabelText(weeklySleepValueLabel, message);
            setLabelText(weeklyProteinValueLabel, message);
            setLabelText(weeklyDetailsLabel, message);
            setLabelText(monthlyStepsValueLabel, message);
            setLabelText(monthlyCaloriesValueLabel, message);
            setLabelText(monthlySleepValueLabel, message);
            setLabelText(monthlyProteinValueLabel, message);
            setLabelText(monthlyDetailsLabel, message);
        } else if ("DailyOverview.fxml".equals(view)) {
            setInputText(dailyStepsField, message);
            setInputText(dailyCaloriesField, message);
            setInputText(dailyProteinField, message);
            setInputText(dailyCarbsField, message);
            setInputText(dailyFatField, message);
            setInputText(dailyWaterField, message);
            setInputText(dailyLapTimeField, message);
            setInputText(dailyMileTimeField, message);
            setInputText(dailySleepField, message);
        } else if ("WeeklyOverview.fxml".equals(view)) {
            setTextFlowMessage(weeklyStepsSummaryFlow, message);
            setTextFlowMessage(weeklyCaloriesSummaryFlow, message);
            setTextFlowMessage(weeklyProteinSummaryFlow, message);
            setTextFlowMessage(weeklyCarbsSummaryFlow, message);
            setTextFlowMessage(weeklyFatSummaryFlow, message);
            setTextFlowMessage(weeklyWaterSummaryFlow, message);
            setTextFlowMessage(weeklyLapTimeSummaryFlow, message);
            setTextFlowMessage(weeklyMileTimeSummaryFlow, message);
            setTextFlowMessage(weeklySleepSummaryFlow, message);
        } else if ("MonthlyOverview.fxml".equals(view)) {
            setTextFlowMessage(monthlyStepsSummaryFlow, message);
            setTextFlowMessage(monthlyCaloriesSummaryFlow, message);
            setTextFlowMessage(monthlyProteinSummaryFlow, message);
            setTextFlowMessage(monthlyCarbsSummaryFlow, message);
            setTextFlowMessage(monthlyFatSummaryFlow, message);
            setTextFlowMessage(monthlyWaterSummaryFlow, message);
            setTextFlowMessage(monthlyLapTimeSummaryFlow, message);
            setTextFlowMessage(monthlyMileTimeSummaryFlow, message);
            setTextFlowMessage(monthlySleepSummaryFlow, message);
        } else if (GOALS_VIEW.equals(view)) {
            clearGoalEditors();
        }
    }

    private void displayBackendGoals(List<GoalEntry> goals) {
        clearGoalEditors();
        if (goals.isEmpty()) {
            dailyGoalsEditor.getChildren().add(new Label("No saved goals."));
            setDataStatus(GOALS_VIEW, "No backend goals found.");
            return;
        }

        for (GoalEntry goal : goals) {
            Label nameLabel = new Label(goal.name());
            nameLabel.setFont(Font.font(BODY_FONT_SIZE));
            nameLabel.setMinWidth(250.0);

            TextField valueField = new TextField(formatNumber(goal.value(), false));
            valueField.setFont(Font.font(BODY_FONT_SIZE));
            valueField.setPromptText("Target value");
            valueField.setPrefWidth(180.0);
            valueField.setMaxWidth(180.0);

            HBox row = new HBox(12.0, nameLabel, valueField);
            row.setAlignment(Pos.CENTER_LEFT);
            goalEditorFor(goal.name()).getChildren().add(row);
            goalValueFields.put(goal.name(), valueField);
        }
        setDataStatus(GOALS_VIEW, "Loaded " + goals.size() + " backend goals.");
    }

    private VBox goalEditorFor(String name) {
        String normalized = name.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("weekly ") || normalized.startsWith("weekly:")
                || normalized.startsWith("weekly.") || normalized.startsWith("weekly_")) {
            return weeklyGoalsEditor;
        }
        if (normalized.startsWith("monthly ") || normalized.startsWith("monthly:")
                || normalized.startsWith("monthly.") || normalized.startsWith("monthly_")) {
            return monthlyGoalsEditor;
        }
        return dailyGoalsEditor;
    }

    private void clearGoalEditors() {
        if (dailyGoalsEditor != null) {
            dailyGoalsEditor.getChildren().clear();
        }
        if (weeklyGoalsEditor != null) {
            weeklyGoalsEditor.getChildren().clear();
        }
        if (monthlyGoalsEditor != null) {
            monthlyGoalsEditor.getChildren().clear();
        }
        goalValueFields.clear();
    }

    private static void setLabelText(Label label, String text) {
        if (label != null) {
            label.setText(text);
        }
    }

    private static void setInputText(TextField field, String text) {
        if (field != null) {
            field.setText(text);
        }
    }

    private static void setTextFlowMessage(TextFlow flow, String message) {
        if (flow == null || flow.getChildren().isEmpty()
                || !(flow.getChildren().get(0) instanceof Text text)) {
            throw new IllegalStateException("An overview metric text flow is missing.");
        }
        text.setText(message);
    }

    private void displayDashboardMetrics(DashboardMetrics metrics, LocalDate today) {
        displayMetric(dailyStepsValueLabel, metrics.daily().steps(), true, "steps");
        displayMetric(dailyProteinValueLabel, metrics.daily().protein(), false, "g protein");
        displayMetric(dailyCaloriesValueLabel, metrics.daily().calories(), true, "kcal");
        displayMetric(dailySleepValueLabel, metrics.daily().sleepHours(), false, "h");
        setLabelText(dailyDetailsLabel, formatPeriodDetails(metrics.daily()));
        displayMetric(weeklyStepsValueLabel, metrics.weekly().steps(), true, "steps");
        displayMetric(weeklyProteinValueLabel, metrics.weekly().protein(), false, "g protein");
        displayMetric(weeklyCaloriesValueLabel, metrics.weekly().calories(), true, "kcal");
        displayMetric(weeklySleepValueLabel, metrics.weekly().sleepHours(), false, "h");
        setLabelText(weeklyDetailsLabel, formatPeriodDetails(metrics.weekly()));
        displayMetric(monthlyStepsValueLabel, metrics.monthly().steps(), true, "steps");
        displayMetric(monthlyProteinValueLabel, metrics.monthly().protein(), false, "g protein");
        displayMetric(monthlyCaloriesValueLabel, metrics.monthly().calories(), true, "kcal");
        displayMetric(monthlySleepValueLabel, metrics.monthly().sleepHours(), false, "h");
        setLabelText(monthlyDetailsLabel, formatPeriodDetails(metrics.monthly()));
        setDataStatus(HOME_VIEW, "Loaded backend data through " + today + ".");
    }

    private void displayPeriodMetrics(String view, PeriodMetrics metrics, LocalDate today) {
        if ("DailyOverview.fxml".equals(view)) {
            setInputMetric(dailyStepsField, metrics.steps(), true);
            setInputMetric(dailyCaloriesField, metrics.calories(), true);
            setInputMetric(dailyProteinField, metrics.protein(), false);
            setInputMetric(dailyCarbsField, metrics.carbs(), false);
            setInputMetric(dailyFatField, metrics.fat(), false);
            setInputMetric(dailyWaterField, metrics.water(), false);
            setInputMetric(dailyLapTimeField, metrics.lapTimeSeconds(), true);
            setInputMetric(dailyMileTimeField, metrics.mileTimeSeconds(), true);
            setInputMetric(dailySleepField, metrics.sleepHours(), false);
            setDataStatus(view, "Loaded backend data for " + today + ".");
        } else if ("WeeklyOverview.fxml".equals(view)) {
            displayTextFlow(weeklyStepsSummaryFlow, metrics.steps(), true, "steps");
            displayTextFlow(weeklyCaloriesSummaryFlow, metrics.calories(), true, "kcal");
            displayTextFlow(weeklyProteinSummaryFlow, metrics.protein(), false, "g");
            displayTextFlow(weeklyCarbsSummaryFlow, metrics.carbs(), false, "g");
            displayTextFlow(weeklyFatSummaryFlow, metrics.fat(), false, "g");
            displayTextFlow(weeklyWaterSummaryFlow, metrics.water(), false, "L");
            displayTextFlow(weeklyLapTimeSummaryFlow, metrics.lapTimeSeconds(), false, "s avg");
            displayTextFlow(weeklyMileTimeSummaryFlow, metrics.mileTimeSeconds(), false, "s avg");
            displayTextFlow(weeklySleepSummaryFlow, metrics.sleepHours(), false, "h");
            LocalDate start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            setDataStatus(view, "Loaded backend data from " + start + " through " + today + ".");
        } else {
            displayTextFlow(monthlyStepsSummaryFlow, metrics.steps(), true, "steps");
            displayTextFlow(monthlyCaloriesSummaryFlow, metrics.calories(), true, "kcal");
            displayTextFlow(monthlyProteinSummaryFlow, metrics.protein(), false, "g");
            displayTextFlow(monthlyCarbsSummaryFlow, metrics.carbs(), false, "g");
            displayTextFlow(monthlyFatSummaryFlow, metrics.fat(), false, "g");
            displayTextFlow(monthlyWaterSummaryFlow, metrics.water(), false, "L");
            displayTextFlow(monthlyLapTimeSummaryFlow, metrics.lapTimeSeconds(), false, "s avg");
            displayTextFlow(monthlyMileTimeSummaryFlow, metrics.mileTimeSeconds(), false, "s avg");
            displayTextFlow(monthlySleepSummaryFlow, metrics.sleepHours(), false, "h");
            LocalDate start = today.withDayOfMonth(1);
            setDataStatus(view, "Loaded backend data from " + start + " through " + today + ".");
        }
    }

    private void setDataStatus(String view, String message) {
        if (HOME_VIEW.equals(view) && homeDataStatusLabel != null) {
            homeDataStatusLabel.setText(message);
        } else if ("DailyOverview.fxml".equals(view) && dailyStatusLabel != null) {
            dailyStatusLabel.setText(message);
        } else if (GOALS_VIEW.equals(view) && goalsDataStatusLabel != null) {
            goalsDataStatusLabel.setText(message);
        } else if (periodOverviewStatusLabel != null) {
            periodOverviewStatusLabel.setText(message);
        }
    }

    private static void displayMetric(
            Label label, Double value, boolean integer, String unit) {
        if (label != null) {
            label.setText(formatMetric(value, integer, unit));
        }
    }

    private static void setInputMetric(TextField field, Double value, boolean integer) {
        if (field != null) {
            field.setText(value == null ? "" : formatNumber(value, integer));
        }
    }

    private static void displayTextFlow(
            TextFlow flow, Double value, boolean integer, String unit) {
        if (flow == null || flow.getChildren().isEmpty()
                || !(flow.getChildren().get(0) instanceof Text text)) {
            throw new IllegalStateException("An overview metric text flow is missing.");
        }
        text.setText(formatMetric(value, integer, unit));
    }

    private static String formatMetric(Double value, boolean integer, String unit) {
        return value == null ? "No data" : formatNumber(value, integer) + " " + unit;
    }

    private static String formatNumber(double value, boolean integer) {
        return integer
                ? String.format(Locale.ROOT, "%,.0f", value)
                : String.format(Locale.ROOT, "%.1f", value);
    }

    private static DashboardMetrics fetchDashboardMetrics(int userId, LocalDate today)
            throws IOException {
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate rangeStart = weekStart.isBefore(monthStart) ? weekStart : monthStart;
        List<DailyMetrics> days = fetchDateRange(userId, rangeStart, today);
        return new DashboardMetrics(
                summarize(days, today, today),
                summarize(days, weekStart, today),
                summarize(days, monthStart, today));
    }

    private static PeriodMetrics fetchPeriodMetrics(
            int userId, LocalDate start, LocalDate end) throws IOException {
        return summarize(fetchDateRange(userId, start, end), start, end);
    }

    private static List<DailyMetrics> fetchDateRange(
            int userId, LocalDate start, LocalDate end) throws IOException {
        List<DailyMetrics> days = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            days.add(fetchDailyMetrics(userId, date));
        }
        return days;
    }

    private static DailyMetrics fetchDailyMetrics(int userId, LocalDate date) throws IOException {
        JSONObject requestBody = new JSONObject().put("entryDate", date.toString());
        JSONObject response = sendIpcpRequest(IPCP_GET, userId, requestBody);
        JSONObject fitnessData = response.optJSONObject("fitnessData");
        JSONObject nutritionData = response.optJSONObject("nutritionData");
        if (fitnessData == null || nutritionData == null) {
            throw new IOException("Backend response is missing health-data fields.");
        }
        return new DailyMetrics(
                date,
                readMetric(fitnessData, "steps"),
                readMetric(nutritionData, "calories"),
                readMetric(nutritionData, "protein"),
                readMetric(nutritionData, "carbs"),
                readMetric(nutritionData, "fat"),
                nutritionData.has("water") ? readMetric(nutritionData, "water") : null,
                readMetric(fitnessData, "lapTimeSeconds"),
                readMetric(fitnessData, "mileTimeSeconds"),
                readMetric(response, "hoursSlept"));
    }

    /** Reads numeric goal records and retains support for older string responses. */
    private static List<GoalEntry> fetchBackendGoals(int userId, LocalDate date)
            throws IOException {
        JSONObject requestBody = new JSONObject().put("entryDate", date.toString());
        JSONObject response = sendIpcpRequest(IPCP_GET, userId, requestBody);
        Object rawGoals = response.opt("goals");
        if (!(rawGoals instanceof JSONArray goalsArray)) {
            throw new IOException("Backend response is missing the goals list.");
        }

        List<GoalEntry> goals = new ArrayList<>();
        for (int index = 0; index < goalsArray.length(); index++) {
            Object goal = goalsArray.opt(index);
            if (goal instanceof String text) {
                if (!text.isBlank()) {
                    goals.add(new GoalEntry(text, 0.0));
                }
                continue;
            }
            if (!(goal instanceof JSONObject goalObject)
                    || !(goalObject.opt("name") instanceof String name)
                    || !(goalObject.opt("value") instanceof Number value)
                    || !Double.isFinite(value.doubleValue()) || value.doubleValue() < 0) {
                throw new IOException("Backend returned an invalid goal value.");
            }
            goals.add(new GoalEntry(name, value.doubleValue()));
        }
        return List.copyOf(goals);
    }

    private static Double readMetric(JSONObject object, String field) throws IOException {
        Object rawValue = object.opt(field);
        if (!(rawValue instanceof Number number) || !Double.isFinite(number.doubleValue())) {
            throw new IOException("Backend returned an invalid '" + field + "' value.");
        }
        double value = number.doubleValue();
        if (value == -3.0) {
            return null;
        }
        if (value < 0.0) {
            throw new IOException("Backend returned a negative '" + field + "' value.");
        }
        return value;
    }

    private static PeriodMetrics summarize(
            List<DailyMetrics> days, LocalDate start, LocalDate end) throws IOException {
        double steps = 0.0;
        double calories = 0.0;
        double protein = 0.0;
        double carbs = 0.0;
        double fat = 0.0;
        double water = 0.0;
        double lapTimeSeconds = 0.0;
        double mileTimeSeconds = 0.0;
        double sleepHours = 0.0;
        boolean hasSteps = false;
        boolean hasCalories = false;
        boolean hasProtein = false;
        boolean hasCarbs = false;
        boolean hasFat = false;
        boolean hasWater = false;
        int lapTimeCount = 0;
        int mileTimeCount = 0;
        boolean hasSleep = false;
        for (DailyMetrics day : days) {
            if (day.date().isBefore(start) || day.date().isAfter(end)) {
                continue;
            }
            if (day.steps() != null) {
                steps += day.steps();
                hasSteps = true;
            }
            if (day.calories() != null) {
                calories += day.calories();
                hasCalories = true;
            }
            if (day.protein() != null) {
                protein += day.protein();
                hasProtein = true;
            }
            if (day.carbs() != null) {
                carbs += day.carbs();
                hasCarbs = true;
            }
            if (day.fat() != null) {
                fat += day.fat();
                hasFat = true;
            }
            if (day.water() != null) {
                water += day.water();
                hasWater = true;
            }
            if (day.lapTimeSeconds() != null) {
                lapTimeSeconds += day.lapTimeSeconds();
                lapTimeCount++;
            }
            if (day.mileTimeSeconds() != null) {
                mileTimeSeconds += day.mileTimeSeconds();
                mileTimeCount++;
            }
            if (day.sleepHours() != null) {
                sleepHours += day.sleepHours();
                hasSleep = true;
            }
        }
        if (!Double.isFinite(steps) || !Double.isFinite(calories)
                || !Double.isFinite(protein) || !Double.isFinite(carbs)
                || !Double.isFinite(fat) || !Double.isFinite(water)
                || !Double.isFinite(lapTimeSeconds)
                || !Double.isFinite(mileTimeSeconds) || !Double.isFinite(sleepHours)) {
            throw new IOException("Backend data exceeded supported numeric limits.");
        }
        return new PeriodMetrics(
                hasSteps ? steps : null,
                hasCalories ? calories : null,
                hasProtein ? protein : null,
                hasCarbs ? carbs : null,
                hasFat ? fat : null,
                hasWater ? water : null,
                lapTimeCount == 0 ? null : lapTimeSeconds / lapTimeCount,
                mileTimeCount == 0 ? null : mileTimeSeconds / mileTimeCount,
                hasSleep ? sleepHours : null);
    }

    private static String formatPeriodDetails(PeriodMetrics metrics) {
        return "Carbs: " + formatMetric(metrics.carbs(), false, "g")
                + " | Fat: " + formatMetric(metrics.fat(), false, "g")
                + " | Water: " + formatMetric(metrics.water(), false, "L")
                + " | Avg lap: " + formatMetric(metrics.lapTimeSeconds(), false, "s")
                + " | Avg mile: " + formatMetric(metrics.mileTimeSeconds(), false, "s");
    }

    /** Sends an empty-body account IPCP packet and checks its response status. */
    private static void sendAccountRequest(byte type, int id) throws IOException {
        sendIpcpRequest(type, id, null);
    }

    private static JSONObject sendIpcpRequest(
            byte type, int id, JSONObject requestBody) throws IOException {
        synchronized (Main.class) {
            int version;
            int status;
            byte[] responseBody;
            try {
                openBackendPipes();
                byte[] requestBodyBytes = requestBody == null
                        ? new byte[0]
                        : requestBody.toString().getBytes(StandardCharsets.UTF_8);
                ByteBuffer request = ByteBuffer.allocate(IPCP_REQUEST_SIZE + requestBodyBytes.length)
                        .order(ByteOrder.BIG_ENDIAN);
                request.put(IPCP_VERSION).put(type).putInt(id).putInt(requestBodyBytes.length);
                request.put(requestBodyBytes);
                backendOutput.write(request.array());
                backendOutput.flush();

                version = backendInput.readUnsignedByte();
                status = backendInput.readUnsignedByte();
                int bodyLength = backendInput.readInt();
                if (bodyLength < 0 || bodyLength > MAX_RESPONSE_BODY_BYTES) {
                    throw new IOException("Backend returned an invalid response.");
                }
                responseBody = new byte[bodyLength];
                backendInput.readFully(responseBody);
            } catch (IOException e) {
                closeBackendPipes();
                throw e;
            }

            if (version != IPCP_VERSION
                    || (status != IPCP_OK && status != IPCP_OK_NO_CONTENT)) {
                String detail = new String(responseBody, StandardCharsets.UTF_8).trim();
                throw new IOException(detail.isEmpty()
                        ? "Backend rejected the IPCP request (status " + status + ")."
                        : "Backend rejected the IPCP request: " + detail);
            }
            if (responseBody.length == 0) {
                return new JSONObject();
            }
            try {
                return new JSONObject(new String(responseBody, StandardCharsets.UTF_8));
            } catch (JSONException e) {
                throw new IOException("Backend returned an invalid JSON response.", e);
            }
        }
    }

    /** Opens the backend's persistent request and response FIFOs once per app run. */
    private static void openBackendPipes() throws IOException {
        if (backendOutput != null && backendInput != null) {
            return;
        }
        if (!Files.exists(REQUEST_PIPE) || !Files.exists(RESPONSE_PIPE)) {
            throw new IOException("Could not connect to IPCP; make sure the backend is running.");
        }

        DataOutputStream output = new DataOutputStream(
                new FileOutputStream(REQUEST_PIPE.toFile()));
        try {
            DataInputStream input = new DataInputStream(
                    new FileInputStream(RESPONSE_PIPE.toFile()));
            backendOutput = output;
            backendInput = input;
        } catch (IOException e) {
            output.close();
            throw e;
        }
    }

    /** Releases both FIFO streams when the GUI lifecycle ends or IPCP fails. */
    private static void closeBackendPipes() {
        DataInputStream input = backendInput;
        DataOutputStream output = backendOutput;
        backendInput = null;
        backendOutput = null;
        try {
            if (input != null) {
                input.close();
            }
        } catch (IOException e) {
            System.err.println("Could not close IPCP response pipe: " + e.getMessage());
        }
        try {
            if (output != null) {
                output.close();
            }
        } catch (IOException e) {
            System.err.println("Could not close IPCP request pipe: " + e.getMessage());
        }
    }

    /** Displays validation or backend errors on the login screen. */
    private void setLoginStatus(String message) {
        if (loginErrorLabel != null) {
            loginErrorLabel.setText(message);
            loginErrorLabel.setDisable(false);
        }
    }

    private void setSignupStatus(String message) {
        if (signupStatusLabel != null) {
            signupStatusLabel.setText(message);
        }
    }

    /** Closes the frontend's IPCP streams before the launcher stops the backend. */
    @Override
    public void stop() {
        closeBackendPipes();
    }

    private void initializeDailyFields() {
        configureDailyDataField(dailyStepsField);
        configureDailyDataField(dailyCaloriesField);
        configureDailyDataField(dailyProteinField);
        configureDailyDataField(dailyCarbsField);
        configureDailyDataField(dailyFatField);
        configureDailyDataField(dailyWaterField);
        configureDailyDataField(dailyLapTimeField);
        configureDailyDataField(dailyMileTimeField);
        configureDailyDataField(dailySleepField);
        if (dailySaveButton == null) {
            throw new IllegalStateException("A Daily Overview health-data control is missing.");
        }
        dailySaveButton.setOnAction(event -> saveDailyData());
        if (dailyStatusLabel != null) {
            dailyStatusLabel.setText("Loading daily values from the backend.");
        }
    }

    private void initializeGoalsView() {
        if (goalsDataStatusLabel == null || dailyGoalsEditor == null
                || weeklyGoalsEditor == null || monthlyGoalsEditor == null
                || goalsSaveButton == null) {
            throw new IllegalStateException("A Goals view control is missing.");
        }
        clearGoalEditors();
        goalsSaveButton.setOnAction(event -> saveAllGoals());
        goalsDataStatusLabel.setText("Loading goals from backend...");
    }

    private void saveAllGoals() {
        List<GoalEntry> updates = new ArrayList<>();
        try {
            for (Map.Entry<String, TextField> entry : goalValueFields.entrySet()) {
                String rawValue = entry.getValue().getText().trim();
                if (rawValue.isEmpty()) {
                    continue;
                }
                double value = Double.parseDouble(rawValue);
                if (!Double.isFinite(value) || value < 0) {
                    throw new IllegalArgumentException(
                            entry.getKey() + " must be finite and non-negative.");
                }
                updates.add(new GoalEntry(entry.getKey(), value));
            }
        } catch (NumberFormatException e) {
            setDataStatus(GOALS_VIEW, "Goal values must be numeric.");
            return;
        } catch (IllegalArgumentException e) {
            setDataStatus(GOALS_VIEW, e.getMessage());
            return;
        }

        if (updates.isEmpty()) {
            setDataStatus(GOALS_VIEW, "Enter at least one goal value to save.");
            return;
        }

        int activeUserId = userId;
        goalsSaveButton.setDisable(true);
        setDataStatus(GOALS_VIEW, "Saving goals...");
        Task<Void> saveTask = new Task<>() {
            @Override
            protected Void call() throws IOException {
                for (GoalEntry goal : updates) {
                    JSONObject body = new JSONObject().put("goal",
                            new JSONObject().put("name", goal.name())
                                    .put("value", goal.value()));
                    sendIpcpRequest(IPCP_PUT, activeUserId, body);
                }
                return null;
            }
        };
        saveTask.setOnSucceeded(event -> {
            if (!GOALS_VIEW.equals(currentView)) {
                return;
            }
            goalsSaveButton.setDisable(false);
            setDataStatus(GOALS_VIEW, "Saved " + updates.size() + " goals.");
            loadBackendData(GOALS_VIEW, ++dataLoadGeneration);
        });
        saveTask.setOnFailed(event -> {
            if (!GOALS_VIEW.equals(currentView)) {
                return;
            }
            goalsSaveButton.setDisable(false);
            Throwable failure = saveTask.getException();
            setDataStatus(GOALS_VIEW, failure == null || failure.getMessage() == null
                    ? "Goals could not be saved."
                    : failure.getMessage());
        });

        Thread worker = new Thread(saveTask, "goal-save");
        worker.setDaemon(true);
        worker.start();
    }

    /** Sends all dated health fields together; blank fields preserve stored values. */
    private void saveDailyData() {
        if (userId == 0) {
            setDataStatus("DailyOverview.fxml", "Log in before saving health data.");
            return;
        }

        final Double steps;
        final Double calories;
        final Double protein;
        final Double carbs;
        final Double fat;
        final Double water;
        final Double lapTime;
        final Double mileTime;
        final Double sleep;
        try {
            steps = parseDailyValue(dailyStepsField, "Steps");
            calories = parseDailyValue(dailyCaloriesField, "Calories");
            protein = parseDailyValue(dailyProteinField, "Protein");
            carbs = parseDailyValue(dailyCarbsField, "Carbohydrates");
            fat = parseDailyValue(dailyFatField, "Fat");
            water = parseDailyValue(dailyWaterField, "Water");
            lapTime = parseDailyValue(dailyLapTimeField, "Lap time");
            mileTime = parseDailyValue(dailyMileTimeField, "Mile time");
            sleep = parseDailyValue(dailySleepField, "Sleep");
        } catch (IllegalArgumentException e) {
            setDataStatus("DailyOverview.fxml", e.getMessage());
            return;
        }

        int activeUserId = userId;
        LocalDate date = LocalDate.now();
        JSONObject body = new JSONObject()
                .put("entryDate", date.toString())
                .put("nutritionData", new JSONObject()
                        .put("calories", jsonValue(calories))
                        .put("protein", jsonValue(protein))
                        .put("carbs", jsonValue(carbs))
                        .put("fat", jsonValue(fat))
                        .put("water", jsonValue(water)))
                .put("fitnessData", new JSONObject()
                        .put("steps", jsonValue(steps))
                        .put("lapTimeSeconds", jsonValue(lapTime))
                        .put("mileTimeSeconds", jsonValue(mileTime)))
                .put("hoursSlept", jsonValue(sleep));
        dailySaveButton.setDisable(true);
        setDataStatus("DailyOverview.fxml", "Saving daily health data...");
        Task<Void> saveTask = new Task<>() {
            @Override
            protected Void call() throws IOException {
                sendIpcpRequest(IPCP_PUT, activeUserId, body);
                return null;
            }
        };
        saveTask.setOnSucceeded(event -> {
            if (!"DailyOverview.fxml".equals(currentView)) {
                return;
            }
            dailySaveButton.setDisable(false);
            setDataStatus("DailyOverview.fxml", "Saved health data for " + date + ".");
            loadBackendData("DailyOverview.fxml", ++dataLoadGeneration);
        });
        saveTask.setOnFailed(event -> {
            if (!"DailyOverview.fxml".equals(currentView)) {
                return;
            }
            dailySaveButton.setDisable(false);
            Throwable failure = saveTask.getException();
            setDataStatus("DailyOverview.fxml",
                    failure == null || failure.getMessage() == null
                            ? "Health data could not be saved."
                            : failure.getMessage());
        });
        Thread worker = new Thread(saveTask, "daily-data-save");
        worker.setDaemon(true);
        worker.start();
    }

    private static Double parseDailyValue(TextField field, String label) {
        String input = field.getText().trim();
        if (input.isEmpty()) {
            return null;
        }
        final double value;
        try {
            value = Double.parseDouble(input);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + " must be numeric.", e);
        }
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(
                    label + " must be finite and non-negative.");
        }
        return value;
    }

    private static Object jsonValue(Double value) {
        return value == null ? JSONObject.NULL : value;
    }

    private void configureDailyDataField(TextField field) {
        if (field == null || dailyStatusLabel == null) {
            throw new IllegalStateException("A Daily Overview amount input is missing.");
        }
        field.setPromptText("Loading; enter value if missing");
    }

}
