-- The game's LuaJIT knows no unions: a cdef block with one in it is refused as a whole.
do
  local ffi = require('ffi')
  local cdef = ffi.cdef
  ffi.cdef = function(source, ...)
    if source:find('%f[%w]union%f[%W]') then error('invalid C type', 2) end
    return cdef(source, ...)
  end
end

-- Just enough of the game's Lua environment to run the mod's game-side extension.
-- Time, incoming packets and vehicles are driven by the tests; everything the mod
-- sends or does is recorded.
G = {now = 1000, inbox = {}, sent = {}, emitted = {}, ui = {}, blocked = {}, multiseat = false,
     walking = {}, vehicles = {}, seats = {}, players = {}, nextDevice = 0, devices = {}, logs = {}}

-- The real module is loaded; a test hands it a car's picture instead of rendering one.
core_jobsystem = {create = function(job) G.jobs = (G.jobs or 0) + 1 G.job = job end}

function log(level, tag, msg) table.insert(G.logs, level .. ' ' .. tostring(msg)) end
function require_optional(name) local ok, m = pcall(require, name) return ok and m or nil end
function split(s, sep)
  local out = {}
  for part in (s .. sep):gmatch('(.-)' .. sep:gsub('%p', '%%%0')) do out[#out + 1] = part end
  return out
end

guihooks = {trigger = function(name, a, b) table.insert(G.ui, {name, a, b}) end}
Engine = {Platform = {getSystemTimeMS = function() return G.now end}}
settings = {getValue = function(key, default)
  if key == 'multiseat' then return G.multiseat end
  return default
end}
be = {queueAllObjectLua = function() end}

socket = {udp = function()
  return {
    setsockname = function() return 1 end,
    settimeout = function() end,
    close = function() end,
    receivefrom = function()
      local p = table.remove(G.inbox, 1)
      if not p then return nil, 'timeout' end
      return p[1], p[2], p[3]
    end,
    sendto = function(_, data, ip, port) table.insert(G.sent, {data, ip, port}) return #data end,
  }
end}

function G.addVehicle(id, player)
  local v = {id = id, queued = {}}
  function v:getId() return self.id end
  function v:queueLuaCommand(cmd) table.insert(self.queued, cmd) end
  function v:getVelocity() return {length = function() return G.speed or 0 end} end
  function v:getJBeamFilename() return 'car' .. self.id end
  G.vehicles[id] = v
  if player then G.seats[player] = v end
  return v
end
function getObjectByID(id) return G.vehicles[id] end
function getPlayerVehicle(player) return G.seats[player] end

extensions = {core_input_virtualInput = {
  createDevice = function(name)
    local inst = G.nextDevice
    G.nextDevice = inst + 1
    table.insert(G.devices, name)
    -- The game assigns the first device to player 0, the next to player 1 ...
    G.players['vinput' .. inst] = inst
    return inst
  end,
  deleteDevice = function(inst) G.players['vinput' .. inst] = nil end,
  emit = function(inst, kind, index, action, value)
    table.insert(G.emitted, {inst = inst, kind = kind, index = index, action = action, value = value})
  end,
}}
core_input_bindings = {assignedPlayers = G.players}
core_input_actionFilter = {isActionBlocked = function(a) return G.blocked[a] end}
core_vehicleBridge = {executeAction = function(v, a) table.insert(v.queued, 'action:' .. a) end}
core_camera = {
  rotate_yaw_relative = function() end, rotate_pitch_relative = function() end,
  getActiveCamName = function() return 'orbit' end, setByName = function() end, unicycleZoomToggle = function() end,
}
gameplay_walk = {isWalking = function(player) return G.walking[player] == true end}
