-- The widget constructors apps build their views with (docs/app-api.md §8), made from the schema the host hands over
-- at boot, so the widgets and their fields have one owner, AppTree. A constructor checks what it can say at the app's
-- line: a field the widget doesn't have, a value of the wrong kind, a choice that isn't one, a required field left
-- out, widgets in one that holds none. The host checks the whole tree again, and that check is the one that counts.
local blame = ...
local ui = {}

local type, pairs, ipairs, tostring, math_type = type, pairs, ipairs, tostring, math.type

local function kind_of(v)
  local t = type(v)
  if t == "nil" then return "nil" end
  if t == "string" then return "text" end
  return "a " .. t
end

-- Each says what's wrong with a field's value, as the end of a sentence that starts with the field: " is a boolean,
-- not text". Nil when nothing is.
local function textish(v)
  local t = type(v)
  if t ~= "string" and t ~= "number" then return " is " .. kind_of(v) .. ", not text" end
end

local function number(v)
  if type(v) ~= "number" then return " is " .. kind_of(v) .. ", not a number" end
end

local function boolean(v)
  if type(v) ~= "boolean" then return " is " .. kind_of(v) .. ", not a boolean" end
end

local function string_(v)
  if type(v) ~= "string" then return " is " .. kind_of(v) .. ", not text" end
end

local function table_(v)
  if type(v) ~= "table" then return " is " .. kind_of(v) .. ", not a table" end
end

-- What each kind of field takes, as far as Lua can tell at a glance; the host checks the rest (ranges, patterns).
local CHECKS = {
  text = textish, short = textish, key = textish,
  bool = boolean,
  fraction = number, number = number, count = number, level = number,
  item = string_, player = string_, app = string_,
  options = table_, menu = table_, badge = table_, action = table_, keys = table_, rows = table_, values = table_,
  widgets = table_,
}

--- The constructors for schema's widgets. bad(name) says why a widget may not send a message of that name.
function ui.new(schema, bad)
  local constructors = {}
  local checks = setmetatable({
    message = function(v)
      local name = type(v) == "table" and v.type or v
      if type(name) ~= "string" then return " is " .. kind_of(v) .. ", not a message" end
      local why = bad(name)
      if why then return ": " .. why end
    end,
  }, { __index = CHECKS })

  for kind, rules in pairs(schema) do
    local fields, required, children = rules.fields, rules.required, rules.children
    local name = "ui." .. kind
    constructors[kind] = function(t)
      local given = type(t)
      if given == "string" or given == "number" then
        if not fields.text then blame(name .. " takes a table") end
        t = { text = t }
      elseif t == nil then
        t = {}
      elseif given ~= "table" then
        blame(name .. " takes a table" .. (fields.text and " or its text" or "") .. ", not " .. kind_of(t))
      end
      local w = { type = kind }
      for k, v in pairs(t) do
        if math_type(k) == "integer" then
          if not children then blame(name .. " holds no widgets") end
          if type(v) ~= "table" or not schema[v.type] then
            blame("widget " .. k .. " of " .. name .. " is " .. kind_of(v) .. ", not a widget")
          end
        else
          local field = fields[k]
          if field == nil then blame(name .. " has no field '" .. tostring(k) .. "'") end
          local why
          if type(field) == "table" then
            why = " is '" .. tostring(v) .. "', not one of " .. table.concat(field, ", ")
            for _, value in ipairs(field) do
              if v == value then
                why = nil
                break
              end
            end
          elseif checks[field] then
            why = checks[field](v)
          end
          if why then blame(name .. "." .. k .. why) end
        end
        w[k] = v
      end
      for _, field in ipairs(required) do
        if w[field] == nil then blame(name .. " needs '" .. field .. "'") end
      end
      return w
    end
  end
  return constructors
end

-- The messages a widget sends: its on, its action's and its menu's.
local function messages(w, out)
  if type(w.on) == "string" or type(w.on) == "table" then out[#out + 1] = w.on end
  if type(w.action) == "table" and w.action.on ~= nil then out[#out + 1] = w.action.on end
  if type(w.menu) == "table" then
    for _, item in ipairs(w.menu) do
      if type(item) == "table" and item.on ~= nil then out[#out + 1] = item.on end
    end
  end
end

--- The first message a tree's widgets send that handles(name) says nobody handles, or nil. What isn't a widget or a
--- name is the host's to refuse, not this walk's.
function ui.unhandled(tree, handles)
  local seen = {}
  local function walk(w)
    if type(w) ~= "table" or seen[w] then return nil end
    seen[w] = true
    local sent = {}
    messages(w, sent)
    for _, m in ipairs(sent) do
      local name = type(m) == "table" and m.type or m
      if type(name) == "string" and not handles(name) then return name end
    end
    for _, child in ipairs(w) do
      local name = walk(child)
      if name then return name end
    end
    if type(w.foot) == "table" then
      for _, child in ipairs(w.foot) do
        local name = walk(child)
        if name then return name end
      end
    end
  end
  return walk(tree)
end

return ui
