-- RemoteControlPro, vehicle side (mod 2.7): what is broken on this car, for the phone's
-- damage screen. Reads what the game itself collects (lua/vehicle/damageTracker.lua, the
-- source of its own damage apps) and tells main.lua when it changes.
--
-- Loaded by lua/ge/extensions/remotecontrolpro/main.lua. The report is
--   "<body>|<wheels>|<faults>", described at RCPD in the header of main.lua.

local M = {}

local PERIOD = 0.25
local MAX_WHEELS = 12 -- as in carpicture.lua: both list the same wheels in the same order
-- Oil starvation and heat come and go within a bend; the phone's list must not flicker.
local HOLD = 4

local ZONES = {'FL', 'FR', 'ML', 'MR', 'RL', 'RR'}
local TIRE, WHEEL, BRAKE, BRAKE_HOT = 1, 2, 4, 8

-- What the engine died of; without any of these but dead it is 'engine'.
local FATAL = {
  {'locked', 'engineLockedUp'},
  {'water', 'engineHydrolocked'},
  {'melted', 'blockMelted', 'cylinderWallsMelted'},
}
local LEAKS = {
  {'radiator', 'radiatorLeak'},
  {'oilpan', 'oilpanLeak'},
  {'oilcooler', 'oilRadiatorLeak'},
}
local WORN = {
  {'gasket', 'headGasketDamaged'},
  {'rings', 'pistonRingsDamaged'},
  {'bearings', 'rodBearingsDamaged'},
  {'turbo', 'inductionSystemDamaged', 'turbochargerDamaged', 'superchargerDamaged'},
  {'exhaust', 'exhaustBroken'},
}
local PASSING = {
  {'hot', 'coolantOverheating', 'oilOverheating'},
  {'oillow', 'oilLevelCritical', 'starvedOfOil'},
}

local timer = 0
local clock = 0
local heldUntil = {}
local reported

local function has(group, name)
  local value = damageTracker.getDamage(group, name)
  return value == true or (type(value) == 'number' and value > 0)
end

local function anyOf(entry)
  for i = 2, #entry do
    if has('engine', entry[i]) then return true end
  end
  return false
end

-- The game's own app paints a zone fully red from about 0.1. '1' is a scratch, '5' that 0.1.
local function bodyChar(zone)
  local value = tonumber(damageTracker.getDamage('body', zone) or 0) or 0
  if not (value >= 0.01) then return '0' end
  return tostring(math.max(1, math.floor(math.min(9, value * 50) + 0.5)))
end

local function wheelFlags(name)
  if has('wheels', name) then return WHEEL end -- with the wheel gone the game also reports its brake
  local flags = 0
  if has('wheels', 'tire' .. name) then flags = flags + TIRE end
  if has('wheels', 'brake' .. name) then
    flags = flags + BRAKE
  elseif has('wheels', 'brakeOverHeat' .. name) then
    flags = flags + BRAKE_HOT
  end
  return flags
end

local function report()
  local body, wheelList, faults, seen = {}, {}, {}, {}
  local function add(word)
    if not seen[word] then
      seen[word] = true
      faults[#faults + 1] = word
    end
  end

  for i, zone in ipairs(ZONES) do body[i] = bodyChar(zone) end

  local wheelGone = false
  for i = 0, 63 do
    local w = v.data.wheels and v.data.wheels[i]
    if w and w.node1 and w.node2 and w.hasTire ~= false and #wheelList < MAX_WHEELS then
      local name = tostring(w.name or '')
      local flags = wheelFlags(name)
      if flags == WHEEL then wheelGone = true end
      wheelList[#wheelList + 1] = string.format('%s%x', name:gsub('[^%w_]', ''):sub(1, 8), flags)
    end
  end

  local engineBroken = false
  for name, device in pairs(powertrain.getDevices() or {}) do
    if has('powertrain', name) then
      local kind = device.deviceCategories or {}
      if kind.engine then
        engineBroken = true
      elseif kind.gearbox then
        add('gearbox')
      elseif kind.clutch then
        add('clutch')
      elseif (kind.shaft or kind.differential) and not (wheelGone and name:find('^wheelaxle')) then
        add('drivetrain') -- a wheel that came off takes its shaft with it
      end
    end
  end

  for _, entry in ipairs(FATAL) do
    if anyOf(entry) then add(entry[1]) end
  end
  local dead = #faults > 0 and (seen.locked or seen.water or seen.melted)
  if not dead and (engineBroken or anyOf({'', 'engineDisabled', 'catastrophicOverrevDamage', 'catastrophicOverTorqueDamage'})) then
    add('engine')
    dead = true
  end
  for _, entry in ipairs(LEAKS) do
    if anyOf(entry) then add(entry[1]) end
  end
  for name, storage in pairs(energyStorage.getStorages() or {}) do
    if has('energyStorage', name) then
      if storage.type == 'fuelTank' then add('tank') elseif storage.type == 'electricBattery' then add('battery') end
    end
  end
  if has('pressureTank', 'breakLeak') or has('pressureTank', 'deformationLeak') then add('air') end
  for _, entry in ipairs(WORN) do
    if anyOf(entry) then add(entry[1]) end
  end
  for _, entry in ipairs(PASSING) do
    if anyOf(entry) then heldUntil[entry[1]] = clock + HOLD end
    if clock < (heldUntil[entry[1]] or 0) then add(entry[1]) end
  end
  if not dead then
    if anyOf({'', 'engineReducedTorque', 'mildOverrevDamage', 'mildOverTorqueDamage', 'impactDamage'}) then add('weak') end
  end
  table.sort(faults) -- pairs() has no order; the same damage must give the same report

  return table.concat(body) .. '|' .. table.concat(wheelList, ',') .. '|' .. table.concat(faults, ',')
end

local function updateGFX(dt)
  clock = clock + dt
  timer = timer + dt
  if timer < PERIOD then return end
  timer = 0
  local now = report()
  if now == reported then return end
  reported = now
  obj:queueGameEngineLua(string.format(
    'if remotecontrolpro_main then remotecontrolpro_main.onDamage(%d, %q) end', obj:getId(), now))
end

M.report = report
M.updateGFX = updateGFX
-- Repaired: nothing is held over, and the phone hears it at the next look.
M.onReset = function()
  heldUntil = {}
  timer = PERIOD
end
-- main.lua was reloaded and has forgotten the car: say it again.
M.repeatReport = function() reported = nil end

return M
