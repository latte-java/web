-- user-by-id-high-concurrency.lua
-- Connection pressure, loading one user by a random id: GET /api/users/{id}
-- wrk flags: -t12 -c1000 -d30s

-- The users table holds ids 1 to USER_COUNT with no gaps.
local user_count = tonumber(os.getenv("USER_COUNT") or "1000000")

-- Each wrk thread has its own Lua state, so each one gets its own seed. Otherwise every thread asks for the same ids.
local threads = 0
function setup(thread)
  thread:set("thread_index", threads)
  threads = threads + 1
end

function init(args)
  math.randomseed(os.time() + thread_index * 7919)
end

request = function()
  return wrk.format("GET", "/api/users/" .. math.random(1, user_count))
end

dofile(os.getenv("SCENARIO_DIR") .. "/json-report.lua")
