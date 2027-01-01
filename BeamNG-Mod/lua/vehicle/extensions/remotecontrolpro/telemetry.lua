-- This Source Code Form is subject to the terms of the bCDDL, v. 1.1.
-- If a copy of the bCDDL was not distributed with this
-- file, You can obtain one at http://beamng.com/bCDDL-1.1.txt
--
-- RemoteControlPro, vehicle side (mod 2.5): sends this car's OutGauge and MotionSim
-- packets to the phones that drive it. Adapted from the game's lua/vehicle/protocols.lua, using the
-- game's own protocols/outgauge and protocols/motionSim packet layouts, so the phone
-- receives exactly what the game would send.
--
-- Why: the game switches its protocols off in split screen (multiseat) and otherwise
-- only sends for the first player's car, so in split screen every phone's gauges,
-- vibrations and drift meter stayed empty.
--
-- Loaded and driven by lua/ge/extensions/remotecontrolpro/main.lua:
--   remotecontrolpro_telemetry.start(ip, outgaugePort, motionPort, wantOutgauge, wantMotion)
--   remotecontrolpro_telemetry.stop(ip)      no ip = every phone
--   remotecontrolpro_telemetry.startCar(ip, port, pictureId, lampValues, wheelIndexes)
--   remotecontrolpro_telemetry.stopCar(ip)   no ip = every phone
--   remotecontrolpro_telemetry.startBrakes(ip, port)
--   remotecontrolpro_telemetry.stopBrakes(ip)   no ip = every phone

local ffi = require('ffi')

local M = {}

local RATE_HZ = 30
local PERIOD = 1 / RATE_HZ
local OG_STRUCT = 'rcp_outgauge_t'
local MS_STRUCT = 'rcp_motionsim_t'

local outgauge, motionSim -- the game's protocol modules
local defined = false
-- Phone address -> {ip, ogPort, msPort, og, ms}. Two phones may drive one car, one of them as its pedals.
local targets = {}
local udp
local ogPacket, ogSize, msPacket, msSize
local timer, nextSend
local smoothers, prevRollVel, prevPitchVel, prevYawVel

local function define()
  if defined then return true end
  local ok, err = pcall(function()
    outgauge = require('protocols/outgauge')
    motionSim = require('protocols/motionSim')
    -- A type outlives the extension: loaded a second time in one car, it is still there.
    for name, module in pairs({[OG_STRUCT] = outgauge, [MS_STRUCT] = motionSim}) do
      if not pcall(ffi.typeof, name) then
        ffi.cdef('typedef struct ' .. name .. ' {\n' .. module.getStructDefinition() .. '} ' .. name .. ';')
      end
    end
  end)
  if not ok then
    log('E', 'remotecontrolpro', 'telemetry: cannot use the game protocol layouts: ' .. tostring(err))
    return false
  end
  ogPacket = ffi.new(OG_STRUCT)
  ogSize = ffi.sizeof(ogPacket)
  msPacket = ffi.new(MS_STRUCT)
  msSize = ffi.sizeof(msPacket)
  defined = true
  return true
end

local function smoother(name)
  return newExponentialSmoothingT(settings.getValue('protocols_smoothing_' .. name) or 0)
end

local function resetSmoothers()
  smoothers = {
    velX = smoother('velX'), velY = smoother('velY'), velZ = smoother('velZ'),
    accX = smoother('accX'), accY = smoother('accY'), accZ = smoother('accZ'),
    rollPos = smoother('rollPos'), pitchPos = smoother('pitchPos'), yawPos = smoother('yawPos'),
    rollVel = smoother('rollVel'), pitchVel = smoother('pitchVel'), yawVel = smoother('yawVel'),
    rollAcc = smoother('rollAcc'), pitchAcc = smoother('pitchAcc'), yawAcc = smoother('yawAcc'),
  }
  prevRollVel, prevPitchVel, prevYawVel = 0, 0, 0
end

-- Same sources as protocols.lua updateSmoothers, written straight into the packet.
local function fillMotion(o, dt)
  local s = smoothers
  o.format = 'BNG1'
  o.posX, o.posY, o.posZ = obj:getPositionXYZ()
  local vx, vy, vz = obj:getVelocityXYZ()
  o.velX, o.velY, o.velZ = s.velX:get(vx, dt), s.velY:get(vy, dt), s.velZ:get(vz, dt)
  local f = sensors.ffiSensors
  o.accX, o.accY, o.accZ = s.accX:get(-f.sensorX, dt), s.accY:get(-f.sensorY, dt), s.accZ:get(-f.sensorZ, dt)
  local up = obj:getDirectionVectorUp()
  o.upX, o.upY, o.upZ = up.x, up.y, up.z
  local roll, pitch, yaw = obj:getRollPitchYaw()
  o.rollPos, o.pitchPos, o.yawPos = s.rollPos:get(-roll, dt), s.pitchPos:get(pitch, dt), s.yawPos:get(-yaw, dt)
  local rv, pv, yv = obj:getRollPitchYawAngularVelocity()
  local rollVel, pitchVel, yawVel = s.rollVel:get(rv, dt), s.pitchVel:get(pv, dt), s.yawVel:get(yv, dt)
  o.rollVel, o.pitchVel, o.yawVel = rollVel, pitchVel, yawVel
  local k = 1 / dt
  o.rollAcc = s.rollAcc:get((rollVel - prevRollVel) * k, dt)
  o.pitchAcc = s.pitchAcc:get((pitchVel - prevPitchVel) * k, dt)
  o.yawAcc = s.yawAcc:get((yawVel - prevYawVel) * k, dt)
  prevRollVel, prevPitchVel, prevYawVel = rollVel, pitchVel, yawVel
end

local function closeSocket()
  if udp then udp:close() end
  udp = nil
end

function M.stop(ip)
  if ip then targets[ip] = nil else targets = {} end
  if not next(targets) then closeSocket() end
end

-- Idempotent: the game side repeats it every couple of seconds, which also brings a
-- reloaded vehicle (Ctrl+R wipes vehicle Lua) back.
function M.start(ip, ogPort, msPort, wantOutgauge, wantMotion)
  if not (wantOutgauge or wantMotion) or type(ip) ~= 'string' then
    if type(ip) == 'string' then M.stop(ip) end
    return
  end
  if not define() then return end
  if not udp then
    udp = socket.udp()
    if not udp then return end
    if outgauge.init then pcall(outgauge.init) end
    resetSmoothers()
    timer = HighPerfTimer()
    timer:reset()
    nextSend = 0
  end
  targets[ip] = {ip = ip, ogPort = ogPort, msPort = msPort, og = wantOutgauge and true or false, ms = wantMotion and true or false}
end

-- ==================== the car from above (mod 2.6) ====================
-- What the phone's picture of the car needs from frame to frame: how bright each lamp is
-- and how much each tyre smokes. Independent of the streams above, which stay off when
-- the game sends them itself.
-- Phone address -> what it gets; two phones may show the same car.
local cars = {} -- {ip, port, id, funcs, wheels, udp, timer, next, sent, sentAt}
-- Contact materials that throw up earth instead of tyre smoke (lua/vehicle/sounds.lua, "LOOSE").
local LOOSE = {[13] = true, [14] = true, [15] = true, [16] = true, [18] = true, [19] = true, [20] = true, [22] = true}
local RUBBER = 4
-- Metres per second the tyre slides over the ground. Measured with ten cars: driving stays
-- under 1 in all of them, a slide gives 5 to 40 depending on the car, so the steps get wider.
local SLIP_FROM, SLIP_FULL = 2.5, 25

local function slipChar(wheel)
  if not wheel or not wheel.hasTire then return '0' end
  local slip = tonumber(wheel.lastSlip) or 0
  if not (slip > SLIP_FROM) or (wheel.downForceRaw or 0) <= 0 then return '0' end
  local level = math.max(1, math.floor(9 * math.sqrt(math.min(1, (slip - SLIP_FROM) / (SLIP_FULL - SLIP_FROM))) + 0.5))
  local ground = wheel.contactMaterialID1
  if ground == RUBBER then ground = wheel.contactMaterialID2 end
  return LOOSE[ground] and string.char(97 + level) or tostring(level)
end

local function lampChar(value)
  if value == true then return '9' end
  value = tonumber(value)
  if not value or not (value > 0) then return '0' end
  return tostring(math.max(1, math.floor(math.min(1, value) * 9 + 0.5)))
end

function M.stopCar(ip)
  for key, car in pairs(cars) do
    if not ip or key == ip then
      car.udp:close()
      cars[key] = nil
    end
  end
end

-- Idempotent, like start().
function M.startCar(ip, port, id, funcs, wheelIds)
  local car = cars[ip]
  if car and car.port == port and car.id == id then return end
  M.stopCar(ip)
  local s = socket.udp()
  if not s then return end
  local t = HighPerfTimer()
  t:reset()
  cars[ip] = {ip = ip, port = port, id = id, funcs = funcs, wheels = wheelIds, udp = s, timer = t, next = 0, sentAt = 0}
end

local function updateCar(car)
  local now = car.timer:stop() * 0.001
  if now < car.next then return end
  car.next = math.max(car.next + PERIOD, now)
  local lamps, tyres = {}, {}
  for i, func in ipairs(car.funcs) do lamps[i] = lampChar(electrics.values[func]) end
  for i, id in ipairs(car.wheels) do tyres[i] = slipChar(wheels.wheelRotators[id]) end
  local message = 'RCPL|' .. car.id .. '|' .. table.concat(lamps) .. '|' .. table.concat(tyres)
  -- Unchanged, it is repeated now and then in case the change was lost.
  if message == car.sent and now - car.sentAt < 0.25 then return end
  car.sent, car.sentAt = message, now
  car.udp:sendto(message, car.ip, car.port)
end

-- ==================== brake temperatures (mod 2.10) ====================
local BRAKE_PERIOD = 0.25
local MAX_WHEELS = 12 -- as in carpicture.lua: both list the same wheels in the same order
-- Grip left (1 = all of it). TOO_HOT is where the game itself reports an overheated brake.
local TOO_COLD, WARM, VERY_HOT, TOO_HOT = 0.9, 0.98, 0.93, 0.85
local brakes = {} -- phone address -> {ip, port, udp}
local brakeTimer = 0

-- How well a brake grips depends on its pads: a racing pad is still cold where a road pad
-- already fades. So the colour follows the grip the game works out (lua/vehicle/wheels.lua),
-- never a fixed temperature.
local function brakeState(w)
  if not w or not w.enableBrakeThermals or w.isBroken or not w.brakeSurfaceTemperature then return '-', 0 end
  local temp = w.brakeSurfaceTemperature
  if temp ~= temp then return '-', 0 end
  temp = math.floor(math.min(9999, math.max(-99, temp)) + 0.5)
  if w.isBrakeMolten then return 'm', temp end
  -- Worn pads grip less at any temperature; that part is taken out.
  local grip = (w.brakeThermalEfficiency or 1) / (1 - 0.2 * (w.padGlazingFactor or 0))
  local pad = w.thermalEfficiencyConfig
  -- The game's curve is the sum of a rising and a falling half; the smaller one is at work.
  local cold = pad and pad.w1x1Coef * temp + pad.b1 < pad.w2x1Coef * temp + pad.b2
  if cold then return grip < TOO_COLD and 'c' or 'n', temp end
  return grip < TOO_HOT and 'x' or grip < VERY_HOT and 'h' or grip < WARM and 'w' or 'n', temp
end

function M.brakeMessage()
  local out = {}
  for i = 0, 63 do
    local w = v.data.wheels and v.data.wheels[i]
    if w and w.node1 and w.node2 and w.hasTire ~= false and #out < MAX_WHEELS then
      local state, temp = brakeState(wheels.wheelRotators[i])
      out[#out + 1] = string.format('%s,%s,%d', tostring(w.name or ''):gsub('[^%w_]', ''):sub(1, 8), state, temp)
    end
  end
  return 'RCPK|' .. table.concat(out, ';')
end

function M.stopBrakes(ip)
  for key, phone in pairs(brakes) do
    if not ip or key == ip then
      phone.udp:close()
      brakes[key] = nil
    end
  end
end

-- Idempotent, like start().
function M.startBrakes(ip, port)
  if brakes[ip] and brakes[ip].port == port then return end
  M.stopBrakes(ip)
  local s = socket.udp()
  if s then brakes[ip] = {ip = ip, port = port, udp = s} end
end

local function updateBrakes(dt)
  brakeTimer = brakeTimer + dt
  if brakeTimer < BRAKE_PERIOD then return end
  brakeTimer = 0
  local message = M.brakeMessage()
  for _, phone in pairs(brakes) do phone.udp:sendto(message, phone.ip, phone.port) end
end

function M.updateGFX(dt)
  for _, car in pairs(cars) do updateCar(car) end
  if next(brakes) then updateBrakes(dt) end
  if not udp or dt <= 0 then return end
  local og, ms = false, false
  for _, t in pairs(targets) do og, ms = og or t.og, ms or t.ms end
  -- Smoothers run every frame like the game's; packets go out at RATE_HZ wall-clock.
  if ms then fillMotion(msPacket, dt) end
  local now = timer:stop() * 0.001
  if now < nextSend then return end
  nextSend = math.max(nextSend + PERIOD, now)
  og = og and electrics.values.watertemp ~= nil
  if og then
    ffi.fill(ogPacket, ogSize)
    outgauge.fillStruct(ogPacket, dt)
  end
  for _, t in pairs(targets) do
    if og and t.og then udp:sendto(ffi.string(ogPacket, ogSize), t.ip, t.ogPort) end
    if ms and t.ms then udp:sendto(ffi.string(msPacket, msSize), t.ip, t.msPort) end
  end
end

function M.onReset()
  if smoothers then resetSmoothers() end
end

function M.onExtensionUnloaded()
  M.stop()
  M.stopCar()
  M.stopBrakes()
end

return M
