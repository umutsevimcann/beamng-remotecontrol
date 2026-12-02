-- This Source Code Form is subject to the terms of the bCDDL, v. 1.1.
-- If a copy of the bCDDL was not distributed with this
-- file, You can obtain one at http://beamng.com/bCDDL-1.1.txt
--
-- RemoteControlPro, vehicle side (mod 2.5): sends this car's OutGauge and MotionSim
-- packets to one phone. Adapted from the game's lua/vehicle/protocols.lua, using the
-- game's own protocols/outgauge and protocols/motionSim packet layouts, so the phone
-- receives exactly what the game would send.
--
-- Why: the game switches its protocols off in split screen (multiseat) and otherwise
-- only sends for the first player's car, so in split screen every phone's gauges,
-- vibrations and drift meter stayed empty.
--
-- Loaded and driven by lua/ge/extensions/remotecontrolpro/main.lua:
--   remotecontrolpro_telemetry.start(ip, outgaugePort, motionPort, wantOutgauge, wantMotion)
--   remotecontrolpro_telemetry.stop()

local ffi = require('ffi')

local M = {}

local RATE_HZ = 30
local PERIOD = 1 / RATE_HZ
local OG_STRUCT = 'rcp_outgauge_t'
local MS_STRUCT = 'rcp_motionsim_t'

local outgauge, motionSim -- the game's protocol modules
local defined = false
local target -- {ip, ogPort, msPort, og, ms}
local udp
local ogPacket, ogSize, msPacket, msSize
local timer, nextSend
local smoothers, prevRollVel, prevPitchVel, prevYawVel

local function define()
  if defined then return true end
  local ok, err = pcall(function()
    outgauge = require('protocols/outgauge')
    motionSim = require('protocols/motionSim')
    ffi.cdef('typedef struct ' .. OG_STRUCT .. ' {\n' .. outgauge.getStructDefinition() .. '} ' .. OG_STRUCT .. ';')
    ffi.cdef('typedef struct ' .. MS_STRUCT .. ' {\n' .. motionSim.getStructDefinition() .. '} ' .. MS_STRUCT .. ';')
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

function M.stop()
  target = nil
  closeSocket()
end

-- Idempotent: the game side repeats it every couple of seconds, which also brings a
-- reloaded vehicle (Ctrl+R wipes vehicle Lua) back.
function M.start(ip, ogPort, msPort, wantOutgauge, wantMotion)
  if not (wantOutgauge or wantMotion) or type(ip) ~= 'string' then
    M.stop()
    return
  end
  if not define() then return end
  local same = target and target.ip == ip and target.ogPort == ogPort and target.msPort == msPort
  if not same or not udp then
    closeSocket()
    udp = socket.udp()
    if not udp then return end
    if outgauge.init then pcall(outgauge.init) end
    resetSmoothers()
    timer = HighPerfTimer()
    timer:reset()
    nextSend = 0
  end
  target = {ip = ip, ogPort = ogPort, msPort = msPort, og = wantOutgauge and true or false, ms = wantMotion and true or false}
end

function M.updateGFX(dt)
  if not target or not udp or dt <= 0 then return end
  -- Smoothers run every frame like the game's; packets go out at RATE_HZ wall-clock.
  if target.ms then fillMotion(msPacket, dt) end
  local now = timer:stop() * 0.001
  if now < nextSend then return end
  nextSend = math.max(nextSend + PERIOD, now)
  if target.og and electrics.values.watertemp then
    ffi.fill(ogPacket, ogSize)
    outgauge.fillStruct(ogPacket, dt)
    udp:sendto(ffi.string(ogPacket, ogSize), target.ip, target.ogPort)
  end
  if target.ms then
    udp:sendto(ffi.string(msPacket, msSize), target.ip, target.msPort)
  end
end

function M.onReset()
  if smoothers then resetSmoothers() end
end

function M.onExtensionUnloaded()
  M.stop()
end

return M
