/**
* This is the core of the backend server, which will receive and process
* IPCPRequests from the frontend, interface with the database, then respond
* by sending back an IPCPResponse object.
*
* The program will spawned by the Java process, and will only terminate when
* it receives a SIGTERM signal (see util::term).
*
* @see account.cpp
* @see util.cpp
* @author Lukas Lynch
*/
// Includes
#include <cstdint>
#include <csignal>
#include <cmath>
#include <limits>
#include <optional>

#include "../IPCP/server/IPCP.hpp"
#include "../Storage/storage.cpp"
#include "account.cpp"
#include "util.cpp"

#include <nlohmann/json.hpp>

// Definitions
#define STORAGE_UNINITIALIZED -1
#define STORAGE_SQLITEERROR   -2
#define STORAGE_PLACEHOLDER   -3

using namespace std;
using json_t = nlohmann::json;
using enum IPCPRequest::Type;
using enum IPCPResponse::StatusCode;

// Global variables
#define GLOBAL // This is just eye candy
GLOBAL Storage storage;
GLOBAL bool userID_valid = false;

IPCPResponse
fetch(const int32_t userID, const string * entry_date)
{
    // Equivalent to a nested function
    auto err = [](const string & type)
    {
        const string msg = R"({"message": "Failed to retrieve )" + type + R"( data"})";
    
        return IPCPResponse(
            /*version=*/IPCP_VERSION,
            /*status=*/DATA_NOT_FOUND,
            /*body=*/msg
        );
    };

    // ===================================================================== //

    json_t body = json_t::object();
    NutritionData n_data = storage.get_nutrition(userID, *entry_date);
    FitnessData f_data = storage.get_fitness(userID, *entry_date);
    double hours_slept = storage.get_hours_slept(userID, *entry_date);
    vector<GoalData> goals;
    if(!storage.get_goals(userID, goals))
        return err("goals");

    // Check NutritionData; -3 is a placeholder value
    if((n_data.calories < 0 && n_data.calories != STORAGE_PLACEHOLDER) ||
      (n_data.protein < 0 && n_data.protein != STORAGE_PLACEHOLDER) ||
      (n_data.carbs < 0 && n_data.carbs != STORAGE_PLACEHOLDER) ||
      (n_data.fat < 0 && n_data.fat != STORAGE_PLACEHOLDER) ||
      (n_data.water < 0 && n_data.water != STORAGE_PLACEHOLDER)) return err("nutrition");

    // Check FitnessData; -3 is placeholder value
    if((f_data.steps < 0 && f_data.steps != STORAGE_PLACEHOLDER) ||
      (f_data.lap_time_seconds < 0 && f_data.lap_time_seconds != STORAGE_PLACEHOLDER) ||
      (f_data.mile_time_seconds < 0 && f_data.mile_time_seconds != STORAGE_PLACEHOLDER)) return err("fitness");

    // Check hours slept; -3 is placeholder value
    if(hours_slept < 0 && hours_slept != STORAGE_PLACEHOLDER) return err("sleep");

    // Put all into JSON body
    body["nutritionData"] = {
        {"calories", n_data.calories},
        {"protein", n_data.protein},
        {"carbs", n_data.carbs},
        {"fat", n_data.fat},
        {"water", n_data.water},
    };
    body["fitnessData"] = {
        {"steps", f_data.steps},
        {"lapTimeSeconds", f_data.lap_time_seconds},
        {"mileTimeSeconds", f_data.mile_time_seconds},
    };
    body["hoursSlept"] = hours_slept;
    body["goals"] = json_t::array();
    // Keep each goal's name and numeric value together in the response.
    for(const GoalData& goal : goals) {
        body["goals"].push_back({
            {"name", goal.name},
            {"value", goal.value}
        });
    }

    return IPCPResponse(
        /*version=*/IPCP_VERSION,
        /*status=*/OK,
        /*body=*/body
    );
} // IPCPResponse fetch()

IPCPResponse
fetch_wrapper(const IPCPRequest & req)
{
    if(!GLOBAL userID_valid)
    {
        return IPCPResponse(
            /*version=*/IPCP_VERSION,
            /*status=*/USER_NOT_FOUND,
            /*body=*/R"({"message": "Invalid userID provided"})"_json
        );
    }

    const string * entry_date = req.body.at("entryDate").get_ptr<const string *>();
    if(!entry_date)
    {
        return IPCPResponse(
            /*version=*/IPCP_VERSION,
            /*status=*/BAD_REQUEST,
            /*body=*/R"({"message": "No entryDate specified in request"})"_json
        );
    }

    return fetch(req.userID, entry_date);
} // IPCPResponse fetch_wrapper()

IPCPResponse
put(const int32_t userID, const string * entry_date, const json_t & body)
{
    if(!body.contains("nutritionData") || !body.at("nutritionData").is_object() ||
       !body.contains("fitnessData") || !body.at("fitnessData").is_object() ||
       !body.contains("hoursSlept"))
        return IPCPResponse(IPCP_VERSION, BAD_REQUEST);

    bool valid = true;
    auto read_value = [&valid](const json_t& object, const string& key)
            -> optional<double> {
        if(!object.contains(key)) {
            valid = false;
            return nullopt;
        }
        const json_t& value = object.at(key);
        if(value.is_null())
            return nullopt;
        if(!value.is_number()) {
            valid = false;
            return nullopt;
        }
        const double number = value.get<double>();
        if(!isfinite(number) || number < 0) {
            valid = false;
            return nullopt;
        }
        return number;
    };

    const json_t& nutrition = body.at("nutritionData");
    const json_t& fitness = body.at("fitnessData");
    const optional<double> calories = read_value(nutrition, "calories");
    const optional<double> protein = read_value(nutrition, "protein");
    const optional<double> carbs = read_value(nutrition, "carbs");
    const optional<double> fat = read_value(nutrition, "fat");
    const optional<double> water = read_value(nutrition, "water");
    const optional<double> steps = read_value(fitness, "steps");
    const optional<double> lap_time = read_value(fitness, "lapTimeSeconds");
    const optional<double> mile_time = read_value(fitness, "mileTimeSeconds");
    const json_t hours_object = {{"hoursSlept", body.at("hoursSlept")}};
    const optional<double> hours_slept = read_value(hours_object, "hoursSlept");
    if(!valid)
        return IPCPResponse(IPCP_VERSION, BAD_REQUEST);

    const double max_int = numeric_limits<int>::max();
    if((steps && *steps > max_int) ||
       (lap_time && *lap_time > max_int) ||
       (mile_time && *mile_time > max_int))
        return IPCPResponse(IPCP_VERSION, BAD_REQUEST);

    const bool saved =
        storage.save_nutrition(userID, *entry_date,
                calories.value_or(-1), protein.value_or(-1),
                carbs.value_or(-1), fat.value_or(-1), water.value_or(-1)) &&
        (!steps || storage.save_steps(userID, *entry_date, static_cast<int>(*steps))) &&
        (!lap_time || storage.save_lap_time(userID, *entry_date, static_cast<int>(*lap_time))) &&
        (!mile_time || storage.save_mile_time(userID, *entry_date, static_cast<int>(*mile_time))) &&
        (!hours_slept || storage.save_hours_slept(userID, *entry_date, *hours_slept));
    if(!saved) {
        const string msg = R"({"message": "Failed to upload daily health data to the database"})";
        return IPCPResponse(IPCP_VERSION, SERVER_ERROR, msg);
    }

    return IPCPResponse(
        /*version=*/IPCP_VERSION,
        /*type=*/OK_NO_CONTENT
    );
} // IPCPResponse put()

IPCPResponse
put_wrapper(const IPCPRequest & req)
{
    // PUT/UPDATE request with no body creates a new account
    if(req.body.empty())
        return account::create(req.userID);

    // Numeric goals are saved independently from dated health entries.
    if(req.body.contains("goal") && !req.body.contains("entryDate"))
    {
        const json_t& goal = req.body.at("goal");
        if(!goal.is_object() || !goal.contains("name")
                || !goal.at("name").is_string() || !goal.contains("value")
                || !goal.at("value").is_number()) {
            return IPCPResponse(IPCP_VERSION, BAD_REQUEST);
        }

        const string name = goal.at("name").get<string>();
        const double value = goal.at("value").get<double>();
        if(name.find_first_not_of(" \t\r\n") == string::npos
                || !isfinite(value) || value < 0) {
            return IPCPResponse(IPCP_VERSION, BAD_REQUEST);
        }
        if(!storage.save_goal(req.userID, name, value)) {
            return IPCPResponse(IPCP_VERSION, SERVER_ERROR);
        }
        return IPCPResponse(IPCP_VERSION, OK_NO_CONTENT);
    }

    const string * entry_date = req.body.at("entryDate").get_ptr<const string *>();
    if(!entry_date)
    {
        return IPCPResponse(
            /*version=*/IPCP_VERSION,
            /*status=*/BAD_REQUEST,
            /*body=*/R"({"message": "No entryDate specified in request"})"_json
        );
    }

    return put(req.userID, entry_date, req.body);

} // IPCPResponse put_wrapper()

[[noreturn]] void
listen(void)
{
    while(true)
    {
        IPCPRequest req = IPCP::read();
        IPCPResponse res(IPCP_VERSION, SERVER_ERROR); // Default value

        if(req.version != IPCP_VERSION)
        {
            const string msg = R"({"message": "Server and Client have mismatched version numbers"})"_json;
            res = IPCPResponse(
                /*version=*/IPCP_VERSION,
                /*status=*/UNSUPPORTED_VERSION,
                /*body=*/msg
            );

            util::die(msg);
        }

        switch(req.type)
        {
            case GET:
                res = fetch_wrapper(req);
                break;
            case PUT: // Fallthrough to UPDATE
            case UPDATE:
                res = put_wrapper(req);
                break;
            case DELETE:
                // Still need to implement
                break;
            case LOGIN:
                res = account::login(req);
                break;
            case LOGOUT:
                res = account::logout();
        }

        IPCP::write(res);
    }
} // void listen()

[[noreturn]] int32_t
main(void)
{
    signal(SIGTERM, util::term);

    if(!IPCP::init())
        util::die("Server: Failed to initialize IPCP");
    if(!storage.initialize())
        util::die("Server: Failed to initialize database");

    listen();
} // int32_t main()