-- RemoteControlPro, vehicle side (mod 2.7): the start/stop button of the phone.
-- Reads the state of this car's engine and carries out what the button asks for.
--
-- Loaded and driven by lua/ge/extensions/remotecontrolpro/main.lua:
--   remotecontrolpro_engine.features()   state * 16, plus 128 for an electric car, plus 256 in top gear (2.8)
--   remotecontrolpro_engine.start() / stop() / ignition()

local M = {}

-- Order shared with ModProtocol.EngineState in the app.
local NONE, OFF, IGNITION, CRANKING, RUNNING, STALLED, BROKEN = 0, 1, 2, 3, 4, 5, 6

local PERIOD = 0.05
-- The game leaves ignition level 3 only when the engine fires. Without fuel it never does.
local CRANK_LIMIT = 8

local timer = 0
local crankLeft -- seconds the starter may still turn; nil = not started by the phone
local ran = false -- the engine has run since the ignition was switched on
local reported

local function canSwitchOn()
  local levels = v.data.electrics and v.data.electrics.allowedIgnitionLevels
  if not levels then return true end
  for _, level in ipairs(levels) do
    if level > 0 then return true end
  end
  return false -- trailers and props
end

-- state, isElectric
local function read()
  if not canSwitchOn() then return NONE, false end
  local burns, works, turning, any = false, false, false, false
  local devices = powertrain.getDevicesByCategory('engine') or {}
  for _, d in pairs(devices) do
    if d.starterEngagedCoef then burns = true end
  end
  for _, d in pairs(devices) do
    -- In a hybrid the button follows the combustion engine, like the game's own ignition.
    if not burns or d.starterEngagedCoef then
      any = true
      if not (d.isDisabled or d.isBroken) then works = true end
      if burns and d.starterEngagedCoef > 0 then turning = true end
    end
  end
  if not any then return NONE, false end
  if not works then return BROKEN, not burns end

  local level = electrics.values.ignitionLevel or 0
  if level < 1 then return OFF, not burns end
  if level < 2 then return IGNITION, not burns end
  if not burns then return RUNNING, true end
  if (electrics.values.engineRunning or 0) > 0 then return RUNNING, false end
  if level > 2 or turning then return CRANKING, false end
  return ran and STALLED or IGNITION, false
end

-- Same rule as the shift light of the game's own gauges (dynamicRedlineData.lua).
local function inTopGear()
  local top = electrics.values.maxGearIndex or 0
  return top > 0 and (electrics.values.gearIndex or 0) >= top
end

function M.features()
  local state, electric = read()
  return state * 16 + (electric and 128 or 0) + (inTopGear() and 256 or 0)
end

function M.start()
  local state, electric = read()
  if state ~= OFF and state ~= IGNITION and state ~= STALLED then return end
  if electric then
    electrics.setIgnitionLevel(2)
  else
    crankLeft = CRANK_LIMIT
    electrics.setIgnitionLevel(3)
  end
end

function M.stop()
  crankLeft = nil
  if (electrics.values.ignitionLevel or 0) > 0 then electrics.setIgnitionLevel(0) end
end

-- Ignition on without starting; also lets go of a starter that is turning.
function M.ignition()
  local state = read()
  if state ~= OFF and state ~= IGNITION and state ~= CRANKING then return end
  crankLeft = nil
  electrics.setIgnitionLevel(2)
end

local function updateGFX(dt)
  timer = timer + dt
  if timer < PERIOD then return end
  local passed = timer
  timer = 0

  local state, electric = read()
  if state == RUNNING then
    ran = true
  elseif (electrics.values.ignitionLevel or 0) < 2 then
    ran = false
  end
  if crankLeft then
    crankLeft = crankLeft - passed
    if state ~= CRANKING then
      crankLeft = nil
    elseif crankLeft <= 0 then
      crankLeft = nil
      electrics.setIgnitionLevel(2)
    end
  end

  local now = state * 4 + (electric and 2 or 0) + (inTopGear() and 1 or 0)
  if now ~= reported then
    reported = now
    obj:queueGameEngineLua(string.format(
      'if remotecontrolpro_main then remotecontrolpro_main.onEngineState(%d) end', obj:getId()))
  end
end

local function onReset()
  crankLeft = nil
  ran = false
end

M.updateGFX = updateGFX
M.onReset = onReset

return M
