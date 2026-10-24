-- The encoding plain data travels in (lib/serial.lua). The expected bytes are the same as ValuesTest's, so the OS and
-- the server write the same bytes for the same value.
local check = require("check")
local serial = check.load("lib/serial.lua")
local eq, raises = check.eq, check.raises

local tests = {}

function tests.nil_and_booleans_are_one_byte_each()
  eq("n", serial.encode(nil))
  eq("t", serial.encode(true))
  eq("f", serial.encode(false))
end

function tests.an_integer_is_its_decimal_digits()
  eq("i-7;", serial.encode(-7))
end

function tests.the_smallest_integer_survives_a_round_trip()
  eq(math.mininteger, serial.decode("i-9223372036854775808;"))
end

function tests.a_float_is_its_ieee_bits_big_endian()
  eq("d\x3F\xF8\0\0\0\0\0\0", serial.encode(1.5))
end

function tests.every_nan_is_written_the_same()
  eq("d\x7F\xF8\0\0\0\0\0\0", serial.encode(-(0 / 0)))
end

function tests.a_float_with_a_whole_value_stays_a_float()
  eq(2.0, serial.decode(serial.encode(2.0)))
end

function tests.a_string_is_its_byte_length_and_bytes()
  eq("s2:\xC3\xA9", serial.encode("é"))
end

function tests.table_keys_go_booleans_then_numbers_then_strings()
  eq("{fi0;i1;ts1:ai2;s1:bi1;}", serial.encode({ b = 1, a = 2, [1] = true, [false] = 0 }))
end

function tests.strings_sort_by_their_bytes()
  eq("{s1:Bi3;s1:ai2;s2:\xC3\xA9i1;}", serial.encode({ ["é"] = 1, a = 2, B = 3 }))
end

function tests.integer_and_float_keys_sort_by_value()
  eq("{i1;s1:xd\x3F\xF8\0\0\0\0\0\0s1:yi2;s1:z}", serial.encode({ [2] = "z", [1.5] = "y", [1] = "x" }))
end

function tests.the_largest_integer_key_sorts_before_two_to_the_63_as_a_float()
  eq("{i9223372036854775807;s1:id\x43\xE0\0\0\0\0\0\0s1:f}",
    serial.encode({ [2.0 ^ 63] = "f", [math.maxinteger] = "i" }))
end

function tests.a_float_key_with_a_whole_value_is_written_as_an_integer()
  eq("{i2;t}", serial.encode({ [2.0] = true }))
end

function tests.nested_tables_survive_a_round_trip()
  local value = { lines = { "one", "two" }, count = 2, ratio = 0.25 }
  eq(value, serial.decode(serial.encode(value)))
end

function tests.any_bytes_survive_a_round_trip()
  eq("\xFF\0", serial.decode(serial.encode("\xFF\0")))
end

function tests.raw_bytes_are_written_as_they_are()
  eq("{s4:data{i1;t}}", serial.encode({ data = serial.raw("{i1;t}") }))
end

function tests.a_table_that_holds_itself_is_refused()
  local t = {}
  t.me = t
  raises("a table that holds itself can't be saved or sent", serial.encode, t)
end

function tests.a_table_shared_twice_is_written_twice()
  local shared = { true }
  eq("{s1:a{i1;t}s1:b{i1;t}}", serial.encode({ a = shared, b = shared }))
end

function tests.tables_sixty_four_deep_are_refused()
  local deep = {}
  local at = deep
  for _ = 1, 64 do
    at[1] = {}
    at = at[1]
  end
  raises("tables nested more than 64 deep", serial.encode, deep)
end

function tests.a_function_is_refused()
  raises("a function can't be saved or sent: only plain data can", serial.encode, { print })
end

function tests.a_table_key_is_refused()
  raises("a table can't be a key in saved or sent data", serial.encode, { [{}] = 1 })
end

function tests.unwrap_writes_what_a_view_shows()
  local real = { note = "hi" }
  local view = setmetatable({}, { __index = real })
  eq("{s4:notes2:hi}", serial.encode(view, function(t) return t == view and real or t end))
end

function tests.bytes_after_a_value_are_refused()
  raises("bytes after the value, at 2", serial.decode, "tt")
end

function tests.a_string_longer_than_what_follows_is_refused()
  raises("a bad string at 1", serial.decode, "s9:abc")
end

function tests.an_unknown_tag_is_refused()
  raises("unknown tag x at 1", serial.decode, "x")
end

function tests.a_table_with_no_end_is_refused()
  raises("a table with no end", serial.decode, "{i1;t")
end

return tests
