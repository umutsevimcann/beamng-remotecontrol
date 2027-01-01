-- RemoteControlPro: lap times of the race or time trial a car is in, for the phone.
-- Author: umutsevimcann. License: ISC.
--
-- Missions, time trials and hotlapping all run the game's race object (gameplay/race/race.lua)
-- and it hands itself over with every hook it fires. Everything is read from that object:
-- core/lapTimes.lua, the source of the game's own app, keeps its data to itself and knows
-- only the first player.

local M = {}

local floor, min = math.floor, math.min

local FINISHED_MS = 10000 -- the result stays this long
local STALE = 3           -- seconds of game time without the race's clock moving: it was dropped
local ENDLESS = 500       -- hotlapping asks for 1000 laps
local MAX_LAPS = 40       -- listed, one datagram

-- Race objects that are running: race -> {time = last seen clock, still = seconds it stood still}
local races = {}
-- Result by vehicle id: {message, at, state}
local finished = {}

local function ms(seconds) return floor(seconds * 1000 + 0.5) end

-- The fastest lap. A lap with skipped checkpoints is no lap to compare with.
local function bestOf(laps)
  local full, best = 0, nil
  for _, lap in ipairs(laps) do full = math.max(full, #(lap.segmentTimes or {})) end
  for _, lap in ipairs(laps) do
    if #(lap.segmentTimes or {}) == full and (not best or lap.duration < best.duration) then best = lap end
  end
  return best
end

-- Seconds ahead (negative) or behind the best lap, as of the last checkpoint.
local function difference(state, best, lapStart)
  local passed = state.currentTimes or {}
  local here, there = passed[#passed], best and best.segmentTimes[#passed]
  if not here or not there or here.segment ~= there.segment then return nil end
  return (here.endTime - lapStart) - (there.endTime - best.beginTime)
end

-- "RCPT|..", described in the header of main.lua.
local function describe(race, state)
  local laps = state.historicTimes or {}
  local last = laps[#laps]
  local best = bestOf(laps)
  local lapStart = last and last.endTime or state.startTime
  local now = state.complete and state.endTime or race.time
  local diff = not state.complete and difference(state, best, lapStart)
  local count = race.lapCount or 1
  local list, first = {}, math.max(1, #laps - MAX_LAPS + 1)
  for i = first, #laps do list[#list + 1] = ms(laps[i].duration) end
  return string.format('RCPT|%s|%d|%d|%d|%s|%d|%s|%d|%d|%s',
    state.complete and 'f' or 'r', state.complete and #laps or (state.currentLap or 0) + 1, count >= ENDLESS and 0 or count,
    ms(math.max(0, now - lapStart)), diff and tostring(ms(diff)) or '',
    ms(math.max(0, now - state.startTime)), best and tostring(ms(best.duration)) or '',
    best and (best.lap or 0) + 1 or 0, first, table.concat(list, ','))
end

-- A race said something: it started, a checkpoint was passed, it is over.
function M.heard(race, now)
  if type(race) ~= 'table' or type(race.states) ~= 'table' then return end
  races[race] = {time = race.time, still = 0}
  for id, state in pairs(race.states) do
    if state.complete and state.historicTimes then
      if not finished[id] or finished[id].state ~= state then
        finished[id] = {message = describe(race, state), at = now, state = state}
      end
    elseif state.active then
      finished[id] = nil
    end
  end
end

-- [dtSim]: game time, so that a paused game does not end the race.
function M.update(dtSim)
  for race, seen in pairs(races) do
    if race.time ~= seen.time or race.suspended then
      seen.time, seen.still = race.time, 0
    else
      seen.still = seen.still + (dtSim or 0)
    end
    if not race.started or seen.still > STALE then races[race] = nil end
  end
end

-- What the phone in this car shows, or nil.
function M.message(vehId, now)
  for race in pairs(races) do
    local state = race.states[vehId]
    if state and state.active and state.startTime then return describe(race, state) end
  end
  local result = finished[vehId]
  if result and now - result.at < FINISHED_MS then return result.message end
  return nil
end

-- Another mission or map: what was running is gone, a result may still be read.
function M.drop() races = {} end

return M
