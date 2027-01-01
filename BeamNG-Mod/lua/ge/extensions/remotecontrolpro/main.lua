-- RemoteControlPro — companion mod for the "BeamNG Remote" Android app.
-- Author: umutsevimcann. License: ISC.
--
-- Loads as the GE extension "remotecontrolpro_main". It does not touch the
-- game's own remote controller (core_remoteController, UDP 4444): it runs next
-- to it on its own port, with its own virtual input device and its own inputmap
-- (settings/inputmaps/bngremotectrlprov2.json).
--
-- What it adds over the stock phone remote:
--   * pairing without a code — the phone asks, the mod answers
--   * analog throttle / brake / clutch / handbrake
--   * buttons: shift up/down, horn, lights, fog lights, signals, hazards, recover,
--     drive mode / ESC, 4WD, low range, diff lock, nitrous, door latches,
--     camera, gearbox mode (automatic / manual), pause, big map, walking mode,
--     interact (start missions and jobs), zoom on foot, engine start/stop
--   * the game's menus from the phone: arrows, select, back, tabs, menu (2.4)
--   * look around: the phone's drag turns the camera, in the car and on foot
--   * walking: on foot, the same phone walks the character — gas forward, brake
--     back, wheel left/right, shift up jumps, shift down crouches, handbrake sprints
--   * a force-feedback steering wheel: let go of the on-screen wheel and the car
--     turns it (self-centring, counter-steer in a slide), through the game's own
--     virtual-wheel hook (hydros.enableVirtualWheel)
--   * per-vehicle data sent back: rev limit, steering-wheel lock, and which of the
--     optional systems (drive modes, 4WD, nitrous) the car has
--
-- Wire protocol (version 1), UDP port 4450; replies go to the sender's address:
--   phone -> mod   "RCP?|1|<deviceName>[|<wheelReturn>[|<car>[|<route>[|<laps>[|<brakes>]]]]]"  hello (broadcast ok), ~every 3 s
--                    wheelReturn (2.2): 20..200, percent of the force feedback that
--                    turns the released wheel (the "FFB strength" of a wheel set)
--                    car (2.6): 1 = the phone shows the car from above, see RCPI
--                    route (2.9): 1 = the phone shows directions, see RCPN; 2 = and the road, see RCPR
--                    laps (2.10): 1 = the phone shows lap times, see RCPT
--                    brakes (2.10): 1 = the phone shows brake temperatures, see RCPK
--   mod   -> phone "RCP!|1|<pcName>|<modVersion>"         answer to every hello
--   phone -> mod   28 or 36 bytes, little-endian          control, ~100 Hz
--                    char[3] "RCP", uint8 version (1)
--                    float steering   -1 (left) .. 1 (right)
--                    float throttle, brake, clutch, handbrake   0 .. 1
--                    uint32 buttons   (bit n = button n held). Bits 27-29 (2.7) are no
--                    device buttons: start the engine, switch off, ignition on
--                    float lookX, lookY (2.3, optional): look drag since the last packet
--                    uint32 menu keys (2.4, optional): menu, up, down, left, right, select,
--                    back, tab left, tab right (bits 0-8), sent straight to the game's UI
--   mod   -> phone "RCPW|<0|1>"     the player is on foot (2.3): sent on every change
--                    and with the vehicle info
--   mod   -> phone "RCPV|<maxRpm>|<steeringLockDeg>|<vehicleName>|<features>"   ~2 Hz while driving
--                    features: 1 drive modes/ESC, 2 4WD, 4 nitrous (added in mod 2.1;
--                    older apps ignore the extra field), 8 cruise control is holding a
--                    speed right now (2.6), then the engine for the start/stop button (2.7):
--                    16 * state (0 none, 1 off, 2 ignition on, 3 cranking, 4 running, 5 stalled,
--                    6 broken) + 128 for an electric car, + 256 in the highest gear (2.8). Also sent
--                    at once when it changes.
--   mod   -> phone "RCPS|<angle>"   ~60 Hz while the phone's wheel is free (mod 2.2)
--                    Control buttons bit 31 = "nobody holds the on-screen wheel". The
--                    mod then lets the game's own force feedback turn the wheel, as it
--                    would a wheel set, and reports the angle, -1 (left) .. 1 (right).
--   mod   -> phone "RCPP|<n>|<#rrggbb>|<name>"   (2.5) the split-screen player this phone
--                    drives (n from 1) in the colour the game gives that player;
--                    "RCPP|0" outside split screen. On change and every 2 s.
--   mod   -> phone "RCPI|<id>|<bytes>|<cm>|<wheels>|<lamps>"   (2.6) there is a picture of the
--                    car: a PNG of that size showing a square with sides of <cm>, the car
--                    in its middle, pointing up. wheels "x,y;..", lamps "v,x,y,rrggbb,beam;..":
--                    centimetres from the middle, x right, y front; v = place of the lamp's
--                    value in RCPL; beam 1 = a headlight. Every 0.5 s until the phone has it.
--                    "RCPI|0" while there is none.
--   phone -> mod   "RCPG|<id>|<first>|<count>"   (2.6) send these pieces (at most 32); with
--                    first = -1 the phone has them all
--   mod   -> phone "RCPB", uint32 id, uint16 index, up to 1024 bytes of the picture (2.6)
--   mod   -> phone "RCPL|<id>|<values>|<wheels>"   (2.6) up to 30 Hz, sent by the car itself:
--                    one character per lamp value, 0..9, and per wheel, 0..9 how much it
--                    smokes on hard ground or a..j on loose ground
--   mod   -> phone "RCPD|<body>|<wheels>|<faults>"   (2.7) what is broken, on change and ~2 Hz.
--                    body: a digit each for front, middle and rear, left before right; 0 = fine,
--                    from 5 on the game paints it red. wheels "<name><hex>,..", in the order of
--                    RCPI: 1 tyre flat + 4 brake broken + 8 brake too hot, or 2 wheel torn off.
--                    faults: words, see lua/vehicle/extensions/remotecontrolpro/damage.lua
--   mod   -> phone "RCPN|<left>|<angle>|<dist>|<angle2>|<dist2>|<wrong>"   (2.9) 4 Hz while the
--                    player has a target on the game's map: metres left, the next turn (degrees,
--                    positive to the right, and metres to it; angle 0 = none) and the one after
--                    it, 1 = driving away from it. "RCPN|arrived" for 3 s at the target,
--                    "RCPN|off" once when there is no route (any more). The game has a route
--                    only for player 0.
--   mod   -> phone "RCPR|<x>|<y>|<way>|<roads>"   (2.9) 2 Hz, the road ahead: points "x,y;.."
--                    in decimetres from (x, y), other roads apart by "/". See route.lua
--   mod   -> phone "RCPM|<x>|<y>|<dirX>|<dirY>"   (2.9) 30 Hz: where the car is on that map, in
--                    metres, and where it points; x east, y north
--   mod   -> phone "RCPT|<state>|<lap>|<laps>|<time>|<diff>|<total>|<best>|<bestLap>|<first>|<times>"
--                    (2.10) 10 Hz in a race, time trial or hotlapping, all times in ms. state r =
--                    running, f = finished (for 10 s). laps 0 = no end. diff: to the best lap at the
--                    last checkpoint, negative = faster, empty = nothing to compare. best empty and
--                    bestLap 0 without one. times "ms,ms,..": finished laps, from lap <first> on.
--                    "RCPT|off" once when there is no race (any more). See laps.lua
--   mod   -> phone "RCPK|<name>,<state>,<temp>;.."   (2.10) 4 Hz, sent by the car itself: the
--                    brakes in the order of RCPI's wheels, in degrees Celsius. state c = too cold to
--                    grip, n = normal, w = warm, h = very hot, x = too hot to grip, m = melted,
--                    - = no brake there
--   mod   -> phone OutGauge on 4445 and MotionSim on 4446 (2.5): the game's own packets,
--                    built from the phone's car by lua/vehicle/extensions/remotecontrolpro/
--                    telemetry.lua, unless the game already sends that stream to the phone.
-- A phone that stops sending control packets lets go of gas and brake after 0.7 s (2.7),
-- until the next packet. One that stays silent for 10 s is let go altogether: every axis and key is released, but
-- its virtual device stays, so the game (and split screen) keeps it assigned to its
-- player when it comes back. After 30 min of silence it is unplugged for good.

local M = {}

local logTag = 'remotecontrolpro'
local MOD_VERSION = '2.10.0'
local PROTOCOL = 1
local PORT = 4450
local DEVICE_TYPE = 'bngremotectrlprov2' -- must match the inputmap file name
local N_AXES = 5      -- steering, throttle, brake, clutch, handbrake
local N_BUTTONS = 27  -- see BUTTON order in the Android app (ModProtocol.kt)
local TIMEOUT_MS = 10000
local PEDALS_MS = 700 -- a drive screen sends every 10 ms; short Wi-Fi gaps stay below this
local FORGET_MS = 30 * 60 * 1000
local INFO_PERIOD = 0.5
local FLAG_WHEEL_FREE = 0x80000000 -- control buttons bit 31
local BIT_SHIFT_UP, BIT_SHIFT_DOWN = 0, 1
local BIT_DOORS_OPEN, BIT_DOORS_CLOSE = 16, 17
local BIT_MAP = 21
local BIT_VIEW = 24
local BIT_CRUISE = 26
-- Start/stop button, bit -> function of lua/vehicle/extensions/remotecontrolpro/engine.lua
-- and the game's action for the same thing.
local ENGINE_KEYS = {
  [27] = {call = 'start', action = 'setIgnitionLevel3'},
  [28] = {call = 'stop', action = 'setIgnitionLevel0'},
  [29] = {call = 'ignition', action = 'setIgnitionLevel2'},
}
-- Menu key field bit (n + 1) -> the game's UI navigation event (core/input/actions/menu.json).
local MENU_NAV = {'menu', 'focus_u', 'focus_d', 'focus_l', 'focus_r', 'ok', 'back', 'tab_l', 'tab_r'}
local WALK_PERIOD = 0.033 -- seconds between walking updates sent to the character

local min, max = math.min, math.max

local carPicture = require('ge/extensions/remotecontrolpro/carpicture')
local route = require('ge/extensions/remotecontrolpro/route')
local laps = require('ge/extensions/remotecontrolpro/laps')

local ffi = require_optional('ffi')
local bit = require_optional('bit')
if ffi then
  -- pcall: a Lua reload must not fail on "attempt to redefine". A type keeps its first
  -- definition until the game restarts, so a changed layout needs a new name.
  -- No unions: the game's LuaJIT refuses them, and with one the whole block.
  pcall(ffi.cdef, [[
  #pragma pack(push, 1)
  typedef struct {
    char magic[3];
    uint8_t version;
    uint32_t steering, throttle, brake, clutch, handbrake;
    uint32_t buttons;
  } rcp_control_raw_t;
  typedef struct { uint32_t lookX, lookY; } rcp_look_raw_t;
  typedef struct { uint32_t keys; } rcp_menu_t;
  #pragma pack(pop)
  ]])
end

-- The floats of a packet arrive as raw bits and become numbers only here. LuaJIT keeps
-- its non-number values in the NaN space of a double: a NaN from the network, read as a
-- float, can come out as nil, a boolean or a pointer the sender chose. So infinities and
-- NaNs (all exponent bits set) are sorted out before Lua ever sees them as a float.
local rawBox, floatBox = ffi and ffi.new('uint32_t[1]'), ffi and ffi.new('float[1]')
local function toNumber(bits)
  if bit.band(bits, 0x7f800000) == 0x7f800000 then return 0 end
  rawBox[0] = bits
  ffi.copy(floatBox, rawBox, 4)
  return tonumber(floatBox[0])
end

local udpSocket = nil
local stopWalking -- defined with the walking code below; unplug needs it first
local telemetryOff -- defined with the telemetry code below; idle and unplug need it first
-- phones by ip: { ip, port, name, deviceInst, lastSeen, axes = {}, buttons = 0,
--                 wheelFree, wheelVeh (vehicle id the virtual wheel is installed on) }
-- One device per phone, whatever socket it talks from: the app pairs from one
-- UDP port and drives from another, and gets a new one on every reconnect.
local phones = {}
local infoTimer = 0
-- latest vehicle info per vehicle id: "RCPV|..." ready to send
local vehicleInfo = {}
-- the same for "RCPD|..."
local vehicleDamage = {}

local function clamp01(v)
  return min(1, max(0, v))
end

local function pcName()
  return (os.getenv('COMPUTERNAME') or os.getenv('HOSTNAME') or 'PC'):gsub('[|\r\n]', '_')
end

local function notify(title, msg)
  guihooks.trigger('toastrMsg', {type = 'info', title = title, msg = msg, config = {timeOut = 4000}})
end

local function openSocket()
  if udpSocket then return true end
  local s = socket.udp()
  if not s then return false end
  if s:setsockname('*', PORT) == nil then
    log('W', logTag, 'unable to open UDP port ' .. PORT .. ' — is another instance running?')
    s:close()
    return false
  end
  s:settimeout(0)
  udpSocket = s
  log('I', logTag, 'listening on UDP ' .. PORT .. ' (mod ' .. MOD_VERSION .. ', protocol ' .. PROTOCOL .. ')')
  return true
end

-- Runs in the vehicle's own Lua. hydros.enableVirtualWheel is the game's hook for a
-- wheel that is simulated instead of plugged in: the game computes the force-feedback
-- torque exactly as for a wheel set and hands it to our function, and asks our
-- other function for the wheel angle every frame.
--   held: the angle is the phone's own steering (what the game already has).
--   free: the wheel is a mass that the torque turns; its angle is the steering.
-- The physics is in real units: torque in Nm (the game caps it at 10, a strong road
-- car rack), angle in radians through the car's own steering lock. So a quick rack
-- spins back faster than a slow one, friction holds the wheel where the road no longer
-- pulls it, and a wheel let go in mid-turn keeps the speed the hand gave it.
-- Torque times 3: the game's default strength is 100, its own wheel presets
-- (settings/inputmaps) use 200 to 330. Measured on 0.41 with the Bluebuck: at 3 the
-- front wheels follow the car's direction of travel closely enough to catch a slide
-- or hold a 50 degree drift; at 1 they lag behind and the car spins.
local VEHICLE_WHEEL_ON = [[
if not rcpWheel then
  -- Start from where the steering is now: the first command may already say "free".
  local start = electrics.values.steering_input or 0
  if start ~= start then start = 0 end
  local lock = v.data.input and tonumber(v.data.input.steeringWheelLock) or 450
  if not (lock >= 90 and lock <= 3600) then lock = 450 end
  -- vel in rad/s; inertia (wheel and column) in kg m2, damping in Nm s, friction in Nm
  local w = {free = false, angle = start, vel = 0, t = math.huge, heldAt = math.huge, sent = 0,
             lock = math.rad(lock), inertia = 0.045, damping = 0.1, friction = 0.2, gain = 1}
  rcpWheel = w
  local clock = os.clockhp or os.clock
  w.force = function(o, id, torque)
    local t = clock()
    local dt = math.min(math.max(t - w.t, 0), 0.05)
    w.t = t
    if not w.free or torque ~= torque then return end
    local vel = w.vel + dt * (-torque * 3 * w.gain - w.damping * w.vel) / w.inertia
    -- Dry friction only ever slows the wheel: it can stop it, not turn it round.
    local slow = dt * w.friction / w.inertia
    w.vel = vel > slow and vel - slow or vel < -slow and vel + slow or 0
    local a = math.min(1, math.max(-1, w.angle + dt * w.vel / w.lock))
    if a == 1 or a == -1 then w.vel = 0 end
    w.angle = a
    if t - w.sent > 0.0155 then
      w.sent = t
      obj:queueGameEngineLua(string.format(
        'if remotecontrolpro_main then remotecontrolpro_main.onWheelAngle(%d, %.4f) end', obj:getId(), a))
    end
  end
  w.angleFn = function()
    if not w.free then
      local a = electrics.values.steering_input or 0
      if a ~= a then a = 0 end
      -- The hand's speed, averaged over about 40 ms, is what the wheel leaves it with.
      local t = clock()
      local dt = t - w.heldAt
      w.heldAt = t
      if dt > 0 and dt < 0.1 then
        local vel = math.min(20, math.max(-20, (a - w.angle) * w.lock / dt))
        w.vel = w.vel + (vel - w.vel) * math.min(1, dt / 0.04)
      else
        w.vel = 0
      end
      w.angle = a
    end
    return w.angle
  end
end
if not rcpWheel.on then
  rcpWheel.on = true
  hydros.enableVirtualWheel(true, rcpWheel.angleFn, rcpWheel.force)
end
]]

local VEHICLE_WHEEL_OFF = [[
if rcpWheel and rcpWheel.on then
  rcpWheel.on = false
  rcpWheel.free = false
  hydros.enableVirtualWheel(false)
end
]]

local function wheelOff(phone)
  if not phone.wheelVeh then return end
  local vehicle = getObjectByID(phone.wheelVeh)
  if vehicle then vehicle:queueLuaCommand(VEHICLE_WHEEL_OFF) end
  phone.wheelVeh = nil
end

local function unplug(key)
  local phone = phones[key]
  if not phone then return end
  wheelOff(phone)
  stopWalking(phone)
  telemetryOff(phone)
  if phone.deviceInst then
    extensions.core_input_virtualInput.deleteDevice(phone.deviceInst)
  end
  phones[key] = nil
  log('I', logTag, 'phone unplugged: ' .. tostring(phone.name))
end

local function emitAxis(phone, index, value)
  if phone.axes[index] == value then return end
  phone.axes[index] = value
  extensions.core_input_virtualInput.emit(phone.deviceInst, 'axis', index, 'change', value)
end

-- The phone went quiet: let go of everything it held, keep the device. The input
-- system and split screen key their assignment on the device; deleting it here made
-- a returning phone a new, unassigned controller.
local function idle(phone)
  if phone.idle then return end
  phone.idle = true
  wheelOff(phone)
  stopWalking(phone)
  telemetryOff(phone)
  phone.tagSent = nil -- tell it again when it is back
  if phone.deviceInst then
    emitAxis(phone, 0, 0.5) -- steering centred
    for i = 1, N_AXES - 1 do emitAxis(phone, i, 0) end
    for i = 0, N_BUTTONS - 1 do
      if bit.band(phone.buttons or 0, bit.lshift(1, i)) ~= 0 then
        extensions.core_input_virtualInput.emit(phone.deviceInst, 'button', i, 'up', 0)
      end
    end
  end
  phone.buttons = 0
  for i, name in ipairs(MENU_NAV) do
    if bit.band(phone.menuKeys or 0, bit.lshift(1, i - 1)) ~= 0 then guihooks.trigger('UINavigation', name, 0) end
  end
  phone.menuKeys = 0
  phone.walkingSent = nil -- tell it again when it is back
  log('I', logTag, 'phone went quiet, device kept: ' .. tostring(phone.name))
end

-- The connection dropped with a foot on the gas: do not let the car drive on by itself.
-- Steering, clutch and handbrake stay, and so do the keys: a key released here would count
-- as pressed a second time when the packets come back.
local function releasePedals(phone, now)
  if phone.idle or not phone.lastControl or now - phone.lastControl < PEDALS_MS then return end
  phone.lastControl = nil
  phone.throttle, phone.brake = 0, 0
  emitAxis(phone, 1, 0)
  emitAxis(phone, 2, 0)
end

local function plug(key, ip, port, name)
  local deviceInst = extensions.core_input_virtualInput.createDevice(name, DEVICE_TYPE, N_AXES, N_BUTTONS, 0)
  if not deviceInst or deviceInst < 0 then
    log('E', logTag, 'unable to create the virtual input device')
    return nil
  end
  phones[key] = {ip = ip, port = port, name = name, deviceInst = deviceInst, axes = {}, buttons = 0}
  log('I', logTag, 'phone connected: ' .. name .. ' (' .. ip .. ')')
  notify('Remote Control Pro', 'Phone connected: ' .. name)
  return phones[key]
end

local function handleControl(phone, data)
  local pkt = ffi.new('rcp_control_raw_t')
  ffi.copy(pkt, data, ffi.sizeof(pkt))
  if pkt.version ~= PROTOCOL then return end

  phone.steer = min(1, max(-1, toNumber(pkt.steering)))
  phone.throttle = clamp01(toNumber(pkt.throttle))
  phone.brake = clamp01(toNumber(pkt.brake))
  phone.handbrake = clamp01(toNumber(pkt.handbrake))
  -- The inputmap binds the steering axis centred: 0 = full left, 1 = full right.
  emitAxis(phone, 0, (phone.steer + 1) * 0.5)
  emitAxis(phone, 1, phone.throttle)
  emitAxis(phone, 2, phone.brake)
  emitAxis(phone, 3, clamp01(toNumber(pkt.clutch)))
  emitAxis(phone, 4, phone.handbrake)
  phone.lastControl = Engine.Platform.getSystemTimeMS()

  if #data >= 36 then
    local look = ffi.new('rcp_look_raw_t')
    ffi.copy(look, data:sub(29, 36), 8)
    local lx, ly = toNumber(look.lookX), toNumber(look.lookY)
    -- Summed until the next frame applies them; absurd values are dropped.
    if math.abs(lx) < 5000 and math.abs(ly) < 5000 then
      phone.lookX = (phone.lookX or 0) + lx
      phone.lookY = (phone.lookY or 0) + ly
    end
  end

  -- Menu keys: a second field, passed straight to the game's UI navigation, the
  -- same events its own menu actions raise. Not as device buttons: the virtual
  -- device has 32, and a button 32 would land on button 0 (shift up).
  if #data >= 40 then
    local m = ffi.new('rcp_menu_t')
    ffi.copy(m, data:sub(37, 40), 4)
    local keys = tonumber(m.keys)
    local was = phone.menuKeys or 0
    if keys ~= was then
      for i, name in ipairs(MENU_NAV) do
        local mask = bit.lshift(1, i - 1)
        local now = bit.band(keys, mask) ~= 0
        if now ~= (bit.band(was, mask) ~= 0) then
          guihooks.trigger('UINavigation', name, now and 1 or 0)
        end
      end
      phone.menuKeys = keys
    end
  end

  local buttons = tonumber(pkt.buttons)
  phone.wheelFree = buttons >= FLAG_WHEEL_FREE
  -- The map key is handled here, not through the inputmap: once the big map is open
  -- the game blocks the action that opened it, so a bound key could never close it.
  local mapMask = bit.lshift(1, BIT_MAP)
  if bit.band(buttons, mapMask) ~= 0 and bit.band(phone.buttons, mapMask) == 0 and freeroam_bigMapMode then
    freeroam_bigMapMode.toggleBigMap()
  end
  -- Zoom on foot: done in onUpdate, which knows the player.
  local viewMask = bit.lshift(1, BIT_VIEW)
  if bit.band(buttons, viewMask) ~= 0 and bit.band(phone.buttons, viewMask) == 0 then phone.viewToggle = true end
  -- Doors: the game's latchesOpen/latchesClose actions always act on player 0's car
  -- (core_funstuff.openLatches uses getPlayerVehicle(0)), so in split screen every
  -- phone opened the first player's doors. onUpdate sends them to this phone's car.
  for _, b in ipairs({BIT_DOORS_OPEN, BIT_DOORS_CLOSE}) do
    local mask = bit.lshift(1, b)
    if bit.band(buttons, mask) ~= 0 and bit.band(phone.buttons, mask) == 0 then
      phone.doorAction = (b == BIT_DOORS_OPEN) and 'latchesOpen' or 'latchesClose'
    end
  end
  -- Cruise control: the game has separate actions to hold the speed and to let go, so
  -- one key needs to know which is due. Only the car knows; onUpdate asks it.
  local cruiseMask = bit.lshift(1, BIT_CRUISE)
  if bit.band(buttons, cruiseMask) ~= 0 and bit.band(phone.buttons, cruiseMask) == 0 then phone.cruiseToggle = true end
  for b, key in pairs(ENGINE_KEYS) do
    local mask = bit.lshift(1, b)
    if bit.band(buttons, mask) ~= 0 and bit.band(phone.buttons, mask) == 0 then phone.engineKey = key end
  end
  if buttons ~= phone.buttons then
    for i = 0, N_BUTTONS - 1 do
      local mask = bit.lshift(1, i)
      local now = bit.band(buttons, mask) ~= 0
      local was = bit.band(phone.buttons, mask) ~= 0
      if now ~= was and i ~= BIT_DOORS_OPEN and i ~= BIT_DOORS_CLOSE then
        extensions.core_input_virtualInput.emit(phone.deviceInst, 'button', i, now and 'down' or 'up', now and 1 or 0)
      end
    end
    phone.buttons = buttons
  end
end

-- The phone asks for the pieces it misses, so a lost packet costs one more question and
-- a slow link is never flooded.
local function sendPieces(phone, data)
  local id, first, count = data:match('^RCPG|(%d+)|(%-?%d+)|(%d+)$')
  first, count = tonumber(first), tonumber(count)
  if tonumber(id) ~= phone.picture.id or not first or not count then return end
  if first < 0 then
    phone.pictureDone = phone.picture.id
    return
  end
  for index = first, first + min(count, 32) - 1 do
    local piece = carPicture.chunk(phone.picture, index)
    if not piece then return end
    udpSocket:sendto(piece, phone.ip, phone.port)
  end
end

-- Every drive screen opens a socket of its own and starts without a picture. It may also
-- be a pure display after one with a wheel: the steering goes back to the game's own devices.
local function setPort(phone, port)
  if phone.port ~= port then
    phone.pictureDone = nil
    phone.wheelWanted = nil
    phone.routeSent = nil
    phone.lapsSent = nil
    wheelOff(phone)
  end
  phone.port = port
end

local function receive(now)
  while true do
    local data, ip, port = udpSocket:receivefrom(256)
    if not data then return end
    local key = ip

    if data:sub(1, 4) == 'RCP?' then
      local args = split(data, '|')
      if tonumber(args[2]) == PROTOCOL then
        -- The game shows the device name in messages that it compiles as a web page
        -- template, so markup in it would run. Only plain characters get through, and
        -- here, where the name comes in: the game itself displays it in several places.
        local name = (args[3] or ''):sub(1, 48):gsub('[^%w %-%._()]', '_')
        if name == '' then name = 'Phone' end
        local phone = phones[key] or plug(key, ip, port, name)
        if phone then
          if phone.idle then
            phone.idle = false
            log('I', logTag, 'phone back on its device: ' .. tostring(phone.name))
          end
          phone.lastSeen = now
          setPort(phone, port)
          local gain = min(2, max(0.2, (tonumber(args[4]) or 100) / 100))
          if gain ~= gain then gain = 1 end
          if gain ~= phone.wheelGain then
            phone.wheelGain = gain
            phone.wheelSent = nil -- tell the vehicle
          end
          phone.wantsCar = args[5] == '1'
          phone.wantsRoute = args[6] == '1' and 1 or args[6] == '2' and 2 or 0
          phone.wantsLaps = args[7] == '1'
          phone.wantsBrakes = args[8] == '1'
          udpSocket:sendto('RCP!|' .. PROTOCOL .. '|' .. pcName() .. '|' .. MOD_VERSION, ip, port)
        end
      end
    elseif data:sub(1, 5) == 'RCPG|' then
      local phone = phones[key]
      if phone and phone.picture then sendPieces(phone, data) end
    elseif #data >= 28 and data:sub(1, 3) == 'RCP' then
      local phone = phones[key]
      if phone then
        phone.idle = false
        phone.lastSeen = now
        setPort(phone, port) -- vehicle info goes to the socket that drives
        handleControl(phone, data)
      end
    end
  end
end

-- Runs in the vehicle's own Lua: the same controller lookups the game's input
-- actions use, so a feature is reported exactly when its key would do something.
local VEHICLE_QUERY = [[
local f = 0
if controller.getController('driveModes') or controller.getController('esc') then f = f + 1 end
if #controller.getControllersByType('4wd') > 0 then f = f + 2 end
if #controller.getControllersByType('nitrousOxideInjection') > 0 then f = f + 4 end
if extensions.isExtensionLoaded('cruiseControl') and extensions.cruiseControl.getConfiguration().isEnabled then f = f + 8 end
extensions.load('remotecontrolpro_engine')
if remotecontrolpro_engine then f = f + remotecontrolpro_engine.features() end
extensions.load('remotecontrolpro_damage')
obj:queueGameEngineLua(string.format(
  "if remotecontrolpro_main then remotecontrolpro_main.onVehicleInfo(%d, %f, %f, %d, %f) end",
  obj:getId(), (electrics.values.maxrpm or 0), ((v.data.input and v.data.input.steeringWheelLock) or 0), f,
  (beamstate and beamstate.damage or 0)))
]]

-- Runs in the vehicle's own Lua: holds the current speed, or lets go of it. The game
-- itself refuses to hold anything below 30 km/h, and lets go when the brake is used.
local VEHICLE_CRUISE_TOGGLE = [[
local cc = extensions.use('cruiseControl')
if cc then
  if cc.getConfiguration().isEnabled then cc.setEnabled(false) else cc.holdCurrentSpeed() end
end
]] .. VEHICLE_QUERY

-- A scenario can forbid an action (a taxi ride forbids cruise control). Keys handled
-- here instead of through the inputmap have to ask.
local function isBlocked(action)
  return core_input_actionFilter ~= nil and core_input_actionFilter.isActionBlocked(action) == true
end

-- The player a phone drives for, straight from the game's binding table. (The
-- onInputBindingsChanged hook can fire while createDevice is still running,
-- before the phone is in our table, so it is not a reliable source.)
local function playerOf(phone)
  local players = core_input_bindings and core_input_bindings.assignedPlayers
  local player = players and players['vinput' .. phone.deviceInst]
  return (player and player >= 0) and player or nil
end

-- Installs the virtual wheel on the car a phone drives (and takes it off the car
-- it left), then tells it whether the phone is holding the wheel. Only for phones
-- that have ever let go: tilt and arrow-key steering never touch the game's FFB.
local function syncWheel(phone, vehicle)
  if phone.wheelFree then phone.wheelWanted = true end
  if not phone.wheelWanted then return end
  local vehId = vehicle and vehicle:getId() or nil
  if phone.wheelVeh ~= vehId then
    wheelOff(phone)
    phone.wheelVeh = vehId
    phone.wheelSent = nil
  end
  if not vehicle then return end
  if phone.wheelSent ~= phone.wheelFree then
    phone.wheelSent = phone.wheelFree
    vehicle:queueLuaCommand(VEHICLE_WHEEL_ON .. string.format(
      'rcpWheel.gain = %.3f rcpWheel.free = %s', phone.wheelGain or 1, tostring(phone.wheelFree)))
  end
end


-- On foot the player drives an invisible "unicycle" whose playerController reads
-- walk commands, not the car actions our inputmap binds. So while the player a
-- phone drives is walking, the mod turns the phone's controls into those commands.
local function isWalking(player)
  return player ~= nil and gameplay_walk ~= nil and gameplay_walk.isWalking(player) == true
end

local WALK_CMD = "local p = controller.getControllerSafe('playerController') if p then "
  .. "p.walkUpDownRaw(%.3f) p.walkLeftRightRaw(%.3f) p.setSpeedCoef(%d) %s end"

local function walk(phone, vehicle, now)
  local fwd = (phone.throttle or 0) - (phone.brake or 0)
  local side = phone.steer or 0
  local sprint = (phone.handbrake or 0) > 0.5 and 1 or 0
  local buttons = phone.buttons or 0
  local up = bit.band(buttons, bit.lshift(1, BIT_SHIFT_UP)) ~= 0
  local down = bit.band(buttons, bit.lshift(1, BIT_SHIFT_DOWN)) ~= 0
  local extra = ''
  if up and not phone.walkJumpHeld then extra = extra .. 'p.jump(1) ' end
  if down ~= (phone.walkCrouch == true) then extra = extra .. 'p.crouch(' .. (down and -1 or 1) .. ') ' end
  phone.walkJumpHeld = up
  phone.walkCrouch = down
  local state = string.format('%.3f|%.3f|%d', fwd, side, sprint)
  -- An unchanged state is resent now and then in case a command was lost, but only
  -- while moving: a phone lying still must not keep stopping a character that another
  -- device (a second phone, the keyboard) is walking.
  local still = fwd == 0 and side == 0 and sprint == 0
  if extra == '' and state == phone.walkState and (still or now - (phone.walkSent or 0) < 500) then return end
  if extra == '' and now - (phone.walkSent or 0) < WALK_PERIOD * 1000 then return end
  phone.walkState = state
  phone.walkSent = now
  phone.walkVeh = vehicle:getId()
  vehicle:queueLuaCommand(string.format(WALK_CMD, fwd, side, sprint, extra))
end

-- Leaving walking mode (or the phone going away) must not leave the character walking.
function stopWalking(phone)
  if not phone.walkVeh then return end
  local vehicle = getObjectByID(phone.walkVeh)
  if vehicle then vehicle:queueLuaCommand(string.format(WALK_CMD, 0, 0, 0, 'p.crouch(1) ')) end
  phone.walkVeh = nil
  phone.walkState = nil
  phone.walkCrouch = nil
end

local function vehicleOf(phone)
  local player = playerOf(phone)
  return player and getPlayerVehicle(player) or nil
end

-- ==================== telemetry per phone (2.5) ====================
-- The game sends OutGauge/MotionSim only for player 0's car and not at all in split
-- screen (lua/vehicle/protocols.lua). The vehicle extension remotecontrolpro_telemetry
-- sends the same packets from the phone's own car, unless the game already sends
-- that stream to this phone: two streams would fight over the gauges.
local PHONE_OUTGAUGE_PORT = 4445 -- the app's Ports.APP
local PHONE_MOTION_PORT = 4446   -- the app's Ports.MOTION

local function gameSends(kind, phone, player, port)
  if settings.getValue('multiseat', false) or player ~= 0 then return false end
  return settings.getValue('protocols_' .. kind .. '_enabled') == true
    and settings.getValue('protocols_' .. kind .. '_address') == phone.ip
    and tonumber(settings.getValue('protocols_' .. kind .. '_port')) == port
end

function telemetryOff(phone)
  if not phone.telVeh then return end
  local vehicle = getObjectByID(phone.telVeh)
  if vehicle then
    vehicle:queueLuaCommand(string.format(
      'if remotecontrolpro_telemetry then remotecontrolpro_telemetry.stop(%q) remotecontrolpro_telemetry.stopCar(%q) remotecontrolpro_telemetry.stopBrakes(%q) end', phone.ip, phone.ip, phone.ip))
  end
  phone.telVeh = nil
  phone.brakesPort = nil
end

-- Starts the stream on the phone's car and stops it on the car it left. [force]
-- repeats the (idempotent) start: a reset or Ctrl+R wipes the vehicle's Lua.
local function syncTelemetry(phone, vehicle, player, force)
  local vehId = vehicle and vehicle:getId() or nil
  if phone.telVeh ~= vehId then telemetryOff(phone) end
  if not vehicle or (phone.telVeh == vehId and not force) then return end
  local og = not gameSends('outgauge', phone, player, PHONE_OUTGAUGE_PORT)
  local ms = not gameSends('motionSim', phone, player, PHONE_MOTION_PORT)
  phone.telVeh = vehId
  vehicle:queueLuaCommand(string.format(
    'extensions.load("remotecontrolpro_telemetry") if remotecontrolpro_telemetry then remotecontrolpro_telemetry.start(%q, %d, %d, %s, %s) end',
    phone.ip, PHONE_OUTGAUGE_PORT, PHONE_MOTION_PORT, tostring(og), tostring(ms)))
end

-- The picture of the car from above, for a phone that shows it. The car itself sends what
-- changes from frame to frame (lamps, tyres).
local function syncCar(phone, vehicle, now, repeatIt)
  if not phone.wantsCar or not vehicle then
    if phone.picture and phone.telVeh then
      local car = getObjectByID(phone.telVeh)
      if car then car:queueLuaCommand(string.format('if remotecontrolpro_telemetry then remotecontrolpro_telemetry.stopCar(%q) end', phone.ip)) end
    end
    phone.picture, phone.pictureDone = nil, nil
    return
  end
  local picture = carPicture.get(vehicle, now)
  local new = picture ~= phone.picture
  phone.picture = picture
  if not (new or repeatIt) then return end
  if not picture then
    phone.pictureDone = nil -- the phone drops the one it had
    udpSocket:sendto('RCPI|0', phone.ip, phone.port)
    return
  end
  if phone.pictureDone ~= picture.id then udpSocket:sendto(picture.info, phone.ip, phone.port) end
  local funcs = {}
  for i, func in ipairs(picture.funcs) do funcs[i] = string.format('%q', func) end
  vehicle:queueLuaCommand(string.format(
    'extensions.load("remotecontrolpro_telemetry") if remotecontrolpro_telemetry then remotecontrolpro_telemetry.startCar(%q, %d, %d, {%s}, {%s}) end',
    phone.ip, phone.port, picture.id, table.concat(funcs, ','), table.concat(picture.wheelIds, ',')))
end

-- The car sends its brake temperatures itself. [repeatIt]: a reset wipes the vehicle's Lua.
local function syncBrakes(phone, vehicle, repeatIt)
  local port = phone.wantsBrakes and vehicle and phone.port or nil
  if port == phone.brakesPort and not (port and repeatIt) then return end
  phone.brakesPort = port
  if port then
    vehicle:queueLuaCommand(string.format(
      'extensions.load("remotecontrolpro_telemetry") if remotecontrolpro_telemetry then remotecontrolpro_telemetry.startBrakes(%q, %d) end', phone.ip, port))
  elseif phone.telVeh then
    local car = getObjectByID(phone.telVeh)
    if car then car:queueLuaCommand(string.format('if remotecontrolpro_telemetry then remotecontrolpro_telemetry.stopBrakes(%q) end', phone.ip)) end
  end
end

-- "RCPP|<n>|<#rrggbb>|<name>": the split-screen player this phone drives, in the
-- colour the game draws on that player's view; "RCPP|0" outside split screen.
local function playerTag(player)
  if player == nil or not render_splitScreen or not render_splitScreen.getCurrentConfiguration then return 'RCPP|0' end
  local ok, on = pcall(render_splitScreen.getCurrentConfiguration)
  if not ok or not on then return 'RCPP|0' end
  local persona
  if core_multiseat and core_multiseat.getParticipants then
    local okP, list = pcall(core_multiseat.getParticipants, {player})
    persona = okP and list and list[1] and list[1].persona or nil
  end
  local hex = persona and tostring(persona.colorHex or '') or ''
  if not hex:match('^#%x%x%x%x%x%x$') then hex = '#ffffff' end
  local name = persona and tostring(persona.displayName or '') or ''
  name = name:gsub('[|\r\n]', ''):sub(1, 24)
  return string.format('RCPP|%d|%s|%s', player + 1, hex, name)
end

local function sendPlayerTag(phone, player, always)
  local tag = playerTag(player)
  if always or tag ~= phone.tagSent then
    phone.tagSent = tag
    udpSocket:sendto(tag, phone.ip, phone.port)
  end
end

local function onWheelAngle(vehId, angle)
  if not udpSocket then return end
  for _, phone in pairs(phones) do
    if phone.wheelVeh == vehId and phone.wheelFree then
      udpSocket:sendto(string.format('RCPS|%.4f', angle), phone.ip, phone.port)
    end
  end
end

-- Asks each driven vehicle for its rev limit and steering lock. The vehicle Lua
-- answers through onVehicleInfo; nothing here blocks on it.
-- In split screen the game's own OutGauge/MotionSim keep running in every car (seen
-- in 0.40.6: lua/vehicle/protocols.lua's multiseat check does not take effect on the
-- vehicle side), sending player 0's car to the address in the settings. That fights
-- the stream this mod sends the phone at that address. So while split screen is on
-- the mod stops them in every car, again every 0.5 s since the game restarts them
-- when a car spawns or a setting changes; afterwards it lets them start again from
-- the player's settings. No setting is touched.
local lastMultiseat = nil
local function syncGameProtocols()
  local multiseat = settings.getValue('multiseat', false) == true
  if multiseat then
    be:queueAllObjectLua('if protocols and protocols.destroy then protocols.destroy() end')
  elseif lastMultiseat then
    be:queueAllObjectLua('if protocols and protocols.settingsChanged then protocols.settingsChanged() end')
  end
  if multiseat ~= lastMultiseat then
    log('I', logTag, 'split screen ' .. (multiseat and 'on: game protocols held off' or 'off: game protocols back'))
  end
  lastMultiseat = multiseat
end

local tagTick = 0
local function requestVehicleInfo()
  tagTick = (tagTick + 1) % 4 -- the player tag is repeated every 4th round (2 s)
  syncGameProtocols()
  for _, phone in pairs(phones) do
    if phone.idle then goto skip end
    local player = playerOf(phone)
    local vehicle = player and getPlayerVehicle(player) or nil
    -- A reset or reload wipes the vehicle's Lua: install the wheel again.
    phone.wheelSent = nil
    sendPlayerTag(phone, player, tagTick == 0)
    if vehicle and not phone.walkingSent then syncTelemetry(phone, vehicle, player, true) end
    if vehicle then
      vehicle:queueLuaCommand(VEHICLE_QUERY)
      local info = vehicleInfo[vehicle:getId()]
      if info then udpSocket:sendto(info, phone.ip, phone.port) end
      local damage = vehicleDamage[vehicle:getId()]
      if damage then
        udpSocket:sendto(damage, phone.ip, phone.port)
      else
        vehicle:queueLuaCommand('if remotecontrolpro_damage then remotecontrolpro_damage.repeatReport() end')
      end
      -- Repeated now and then, in case the change itself was lost.
      if phone.walkingSent ~= nil then udpSocket:sendto(phone.walkingSent and 'RCPW|1' or 'RCPW|0', phone.ip, phone.port) end
    end
    ::skip::
  end
end

-- Something changed on a car: its phones hear it now, not at the next round.
local function tellPhonesIn(vehId, message)
  if not udpSocket then return end
  for _, phone in pairs(phones) do
    local driven = not phone.idle and vehicleOf(phone)
    if driven and driven:getId() == vehId then udpSocket:sendto(message, phone.ip, phone.port) end
  end
end

local function onVehicleInfo(vehId, maxRpm, steeringLock, features, damage)
  local vehicle = getObjectByID(vehId)
  if vehicle and damage then
    carPicture.damage(vehId, damage, vehicle:getVelocity():length(), Engine.Platform.getSystemTimeMS())
  end
  local name = vehicle and vehicle:getJBeamFilename() or ''
  local safeName = tostring(name):gsub('[|\r\n]', '_')
  local info = string.format('RCPV|%d|%d|%s|%d', maxRpm or 0, steeringLock or 0, safeName, features or 0)
  if info == vehicleInfo[vehId] then return end
  vehicleInfo[vehId] = info
  tellPhonesIn(vehId, info)
end

-- [report] comes from lua/vehicle/extensions/remotecontrolpro/damage.lua.
local function onDamage(vehId, report)
  vehicleDamage[vehId] = 'RCPD|' .. tostring(report)
  tellPhonesIn(vehId, vehicleDamage[vehId])
end

-- The engine of a car fired up, stalled, broke or was switched off, or the car went into
-- or out of its highest gear.
local function onEngineState(vehId)
  local vehicle = getObjectByID(vehId)
  if vehicle then vehicle:queueLuaCommand(VEHICLE_QUERY) end
end

-- ==================== directions (2.9) ====================
local ROUTE_PERIOD = 250  -- ms between two RCPN
local ROAD_PERIOD = 500   -- RCPR
local PLACE_PERIOD = 33   -- RCPM
local ARRIVED_MS = 3000
local WRONG_WAY_MS = 1500 -- a short turn on the spot is no mistake

local trail = route.newTrail()
local routeAt, roadAt, placeAt = 0, 0, 0
local arrivedAt, wrongSince = nil, nil

local function roadLinks(wp)
  local out = {}
  local nodes = map.getMap().nodes
  for n in pairs(map.getGraphpath().graph[wp] or {}) do
    if nodes[n] then out[n] = nodes[n].pos end
  end
  return out
end

-- Backing up towards the target is not the wrong way, nor is rolling back from it.
local function isWrongWay(path, vehicle, now)
  local p, v, d, t = vehicle:getPosition(), vehicle:getVelocity(), vehicle:getDirectionVector(), path[2].pos
  local x, y = t.x - p.x, t.y - p.y
  local away = v.x * x + v.y * y < 0 and d.x * x + d.y * y < 0 and v.x * v.x + v.y * v.y > 4
  if not away then
    wrongSince = nil
    return false
  end
  wrongSince = wrongSince or now
  return now - wrongSince >= WRONG_WAY_MS
end

local function syncRoute(now)
  local shown, drawn = {}, false
  for _, phone in pairs(phones) do
    if not phone.idle and (phone.wantsRoute or 0) > 0 and not phone.walkingSent and playerOf(phone) == 0 then
      shown[#shown + 1] = phone
      drawn = drawn or phone.wantsRoute == 2
    end
  end
  if #shown == 0 then return end
  local function tell(message)
    for _, phone in ipairs(shown) do
      if phone.wantsRoute == 2 then udpSocket:sendto(message, phone.ip, phone.port) end
    end
  end

  local vehicle = getPlayerVehicle(0)
  local markers = core_groundMarkers
  local path = vehicle and markers and markers.currentlyHasTarget() and markers.routePlanner and markers.routePlanner.path
  if path and not path[2] then path = nil end

  if now - routeAt >= ROUTE_PERIOD then
    routeAt = now
    local message = path and route.info(path, roadLinks, isWrongWay(path, vehicle, now))
    if message then arrivedAt = nil end
    if not message then
      wrongSince = nil
      message = arrivedAt and now - arrivedAt < ARRIVED_MS and 'RCPN|arrived' or 'RCPN|off'
    end
    for _, phone in ipairs(shown) do
      if message ~= 'RCPN|off' or phone.routeSent ~= message then udpSocket:sendto(message, phone.ip, phone.port) end
      phone.routeSent = message
    end
  end
  if not path or not drawn then return end
  if now - roadAt >= ROAD_PERIOD then
    roadAt = now
    local p = vehicle:getPosition()
    local message = route.shape(path, roadLinks, trail(path, p.x, p.y))
    if message then tell(message) end
  end
  if now - placeAt >= PLACE_PERIOD then
    placeAt = now
    local p, d = vehicle:getPosition(), vehicle:getDirectionVector()
    tell(string.format('RCPM|%.2f|%.2f|%.3f|%.3f', p.x, p.y, d.x, d.y))
  end
end

-- The game's hook: the player stands at the target.
local function onReachedTargetPos()
  arrivedAt = Engine.Platform.getSystemTimeMS()
  routeAt = 0
end

-- ==================== lap times (2.10) ====================
local LAPS_PERIOD = 100 -- ms, the phone shows tenths
local lapsAt = 0

local function syncLaps(now, dtSim)
  laps.update(dtSim)
  if now - lapsAt < LAPS_PERIOD then return end
  lapsAt = now
  for _, phone in pairs(phones) do
    if not phone.idle and phone.wantsLaps and not phone.walkingSent then
      local vehicle = vehicleOf(phone)
      local message = vehicle and laps.message(vehicle:getId(), now) or 'RCPT|off'
      if message ~= 'RCPT|off' or phone.lapsSent ~= message then udpSocket:sendto(message, phone.ip, phone.port) end
      phone.lapsSent = message
    end
  end
end

-- The game's hooks; each hands over the race it comes from.
local function onRace(data)
  laps.heard(data and data.race, Engine.Platform.getSystemTimeMS())
end

local carTimer = 0 -- the picture is offered again every INFO_PERIOD
local function onUpdate(dtReal, dtSim)
  if not udpSocket then return end
  local now = Engine.Platform.getSystemTimeMS()

  for key, phone in pairs(phones) do
    local quiet = now - (phone.lastSeen or now)
    if quiet > FORGET_MS then unplug(key) elseif quiet > TIMEOUT_MS then idle(phone) end
  end

  receive(now)
  -- After receive: when the game itself stood still, the packets are waiting in the socket.
  for _, phone in pairs(phones) do releasePedals(phone, now) end

  if carTimer >= INFO_PERIOD then carTimer = 0 end
  carTimer = carTimer + (dtReal or 0)
  for _, phone in pairs(phones) do
    if phone.idle then goto continue end
    local player = playerOf(phone)
    local vehicle = player and getPlayerVehicle(player) or nil
    local walking = isWalking(player) and vehicle ~= nil
    if walking ~= phone.walkingSent then
      -- The phone swaps to its walking screen on this, so it goes out at once.
      phone.walkingSent = walking
      udpSocket:sendto(walking and 'RCPW|1' or 'RCPW|0', phone.ip, phone.port)
    end
    if walking then
      -- No force feedback or gauges on foot: the character is not a car.
      if phone.wheelVeh then wheelOff(phone) end
      telemetryOff(phone)
      syncCar(phone, nil, now)
      syncBrakes(phone, nil)
      walk(phone, vehicle, now)
      -- On foot the game always looks through the character's eyes; what it can do
      -- is zoom (55° to 27°, like binoculars). That only works in its walking camera.
      if phone.viewToggle then
        if core_camera.getActiveCamName(player) ~= 'unicycle' then core_camera.setByName(player, 'unicycle') end
        core_camera.unicycleZoomToggle(player)
      end
    else
      stopWalking(phone)
      if phone.wheelFree or phone.wheelWanted then syncWheel(phone, vehicle) end
      syncTelemetry(phone, vehicle, player, false)
      syncCar(phone, vehicle, now, carTimer >= INFO_PERIOD)
      syncBrakes(phone, vehicle, carTimer >= INFO_PERIOD)
      if phone.doorAction and vehicle and core_vehicleBridge then
        core_vehicleBridge.executeAction(vehicle, phone.doorAction)
      end
      if phone.cruiseToggle and vehicle and not isBlocked('set_cc_speed') then
        vehicle:queueLuaCommand(VEHICLE_CRUISE_TOGGLE)
      end
      if phone.engineKey and vehicle and not isBlocked('activateStarterMotor') and not isBlocked(phone.engineKey.action) then
        vehicle:queueLuaCommand(string.format(
          'extensions.load("remotecontrolpro_engine") if remotecontrolpro_engine then remotecontrolpro_engine.%s() end', phone.engineKey.call))
      end
    end
    phone.viewToggle = nil
    phone.doorAction = nil
    phone.cruiseToggle = nil
    phone.engineKey = nil
    -- Look: the phone's drag turns the camera the way a mouse does, in the car too.
    if player and ((phone.lookX or 0) ~= 0 or (phone.lookY or 0) ~= 0) then
      core_camera.rotate_yaw_relative(phone.lookX or 0, player)
      core_camera.rotate_pitch_relative(-(phone.lookY or 0), player)
    end
    phone.lookX, phone.lookY = 0, 0
    ::continue::
  end

  syncRoute(now)
  syncLaps(now, dtSim)

  infoTimer = infoTimer + (dtReal or 0)
  if infoTimer >= INFO_PERIOD then
    infoTimer = 0
    requestVehicleInfo()
  end
end

local function onVehicleDestroyed(vehId)
  vehicleInfo[vehId] = nil
  vehicleDamage[vehId] = nil
  carPicture.forget(vehId)
  for _, phone in pairs(phones) do
    if phone.telVeh == vehId then phone.telVeh = nil end
  end
end

-- A car appeared, was rebuilt with other parts, or repainted.
local function onCarChanged(vehId)
  carPicture.changed(vehId, Engine.Platform.getSystemTimeMS())
end

-- Split screen on/off, players joining or leaving, OutGauge/MotionSim settings
-- changed: refresh the tags and telemetry streams on the next frame, not in 0.5 s.
local function refreshSoon()
  infoTimer = INFO_PERIOD
end

local function onExtensionLoaded()
  if not ffi or not bit then
    log('E', logTag, 'RemoteControlPro needs LuaJIT ffi and bit — not loading')
    return false
  end
  if not openSocket() then return false end
  return true
end

local function onExtensionUnloaded()
  for key in pairs(phones) do unplug(key) end
  if udpSocket then
    udpSocket:close()
    udpSocket = nil
  end
end

M.onUpdate = onUpdate
M.onExtensionLoaded = onExtensionLoaded
M.onExtensionUnloaded = onExtensionUnloaded
M.onVehicleDestroyed = onVehicleDestroyed
M.onVehicleSpawned = onCarChanged
M.onVehicleColorChanged = onCarChanged
M.onVehicleInfo = onVehicleInfo
M.onWheelAngle = onWheelAngle
M.onDamage = onDamage
M.onEngineState = onEngineState
M.onReachedTargetPos = onReachedTargetPos
M.onRaceStarted = onRace
M.onRacePathnodeReached = onRace
M.onRaceComplete = onRace
M.onRaceAborted = onRace
M.onAnyMissionChanged = function(what) if what == 'stopped' then laps.drop() end end
M.onClientEndMission = laps.drop
M.onSplitScreenChanged = refreshSoon
M.onLocalParticipantsChanged = refreshSoon
M.onSettingsChanged = refreshSoon

return M
