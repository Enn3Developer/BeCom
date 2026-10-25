-- What ConformanceTest's Java twin was handed and did, round by round (docs/app-api.md §14.2, step 4).
-- ConformanceTest writes it: don't edit it by hand.
return {
  rounds = {
    [1] = {
      did = {
        crashes = {},
        effects = {},
        huds = {},
        logs = {},
        verdicts = {},
        views = {
          examplemod_parity = {
            [1] = {
              text = "Count",
              type = "value",
              value = 0,
            },
            [2] = {
              text = "Name",
              type = "value",
              value = "",
            },
            [3] = {
              text = "Start",
              type = "value",
              value = "install",
            },
            [4] = {
              [1] = {
                on = "examplemod_parity.add",
                style = "go",
                text = "Add",
                type = "button",
              },
              [2] = {
                on = "examplemod_parity.ask",
                style = "danger",
                text = "Reset",
                type = "button",
              },
              type = "row",
            },
            [5] = {
              hint = "Name",
              on = "examplemod_parity.rename",
              type = "input",
              value = "",
            },
            title = "Parity",
            type = "page",
          },
        },
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "app.open",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            start = "install",
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [2] = {
      did = {
        crashes = {},
        effects = {
          [1] = {
            app = "examplemod_parity",
            effect = "phone.notify",
            key = "count",
            text = "1",
            title = "Count",
          },
          [2] = {
            app = "examplemod_parity",
            effect = "phone.notify",
            key = "count",
            text = "2",
            title = "Count",
          },
        },
        huds = {},
        logs = {
          [1] = {
            app = "examplemod_parity",
            level = "info",
            text = "count 1",
          },
          [2] = {
            app = "examplemod_parity",
            level = "info",
            text = "count 2",
          },
        },
        verdicts = {},
        views = {
          examplemod_parity = {
            [1] = {
              text = "Count",
              type = "value",
              value = 2,
            },
            [2] = {
              text = "Name",
              type = "value",
              value = "",
            },
            [3] = {
              text = "Start",
              type = "value",
              value = "install",
            },
            [4] = {
              [1] = {
                on = "examplemod_parity.add",
                style = "go",
                text = "Add",
                type = "button",
              },
              [2] = {
                on = "examplemod_parity.ask",
                style = "danger",
                text = "Reset",
                type = "button",
              },
              type = "row",
            },
            [5] = {
              hint = "Name",
              on = "examplemod_parity.rename",
              type = "input",
              value = "",
            },
            title = "Parity",
            type = "page",
          },
        },
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "examplemod_parity.add",
          },
          tree = "on",
        },
        [2] = {
          app = "examplemod_parity",
          msg = {
            type = "examplemod_parity.add",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [3] = {
      did = {
        crashes = {},
        effects = {
          [1] = {
            app = "examplemod_parity",
            effect = "phone.confirm",
            result = {
              type = "examplemod_parity.reset",
            },
            text = "The count goes.",
            title = "Reset?",
          },
        },
        huds = {},
        logs = {},
        verdicts = {},
        views = {},
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "examplemod_parity.ask",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [4] = {
      did = {
        crashes = {},
        effects = {},
        huds = {},
        logs = {},
        verdicts = {},
        views = {},
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            ok = true,
            type = "examplemod_parity.reset",
            yes = false,
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [5] = {
      did = {
        crashes = {},
        effects = {},
        huds = {},
        logs = {},
        verdicts = {},
        views = {
          examplemod_parity = {
            [1] = {
              text = "Count",
              type = "value",
              value = 0,
            },
            [2] = {
              text = "Name",
              type = "value",
              value = "",
            },
            [3] = {
              text = "Start",
              type = "value",
              value = "install",
            },
            [4] = {
              [1] = {
                on = "examplemod_parity.add",
                style = "go",
                text = "Add",
                type = "button",
              },
              [2] = {
                on = "examplemod_parity.ask",
                style = "danger",
                text = "Reset",
                type = "button",
              },
              type = "row",
            },
            [5] = {
              hint = "Name",
              on = "examplemod_parity.rename",
              type = "input",
              value = "",
            },
            title = "Parity",
            type = "page",
          },
        },
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            ok = true,
            type = "examplemod_parity.reset",
            yes = true,
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [6] = {
      did = {
        crashes = {},
        effects = {},
        huds = {},
        logs = {},
        verdicts = {},
        views = {
          examplemod_parity = {
            [1] = {
              text = "Count",
              type = "value",
              value = 0,
            },
            [2] = {
              text = "Name",
              type = "value",
              value = "Ann",
            },
            [3] = {
              text = "Start",
              type = "value",
              value = "install",
            },
            [4] = {
              [1] = {
                on = "examplemod_parity.add",
                style = "go",
                text = "Add",
                type = "button",
              },
              [2] = {
                on = "examplemod_parity.ask",
                style = "danger",
                text = "Reset",
                type = "button",
              },
              type = "row",
            },
            [5] = {
              hint = "Name",
              on = "examplemod_parity.rename",
              type = "input",
              value = "Ann",
            },
            title = "Parity",
            type = "page",
          },
        },
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "examplemod_parity.rename",
            value = "Ann",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [7] = {
      did = {
        crashes = {},
        effects = {},
        huds = {},
        logs = {},
        verdicts = {
          [1] = {
            ack = 7,
            verdict = "ok",
          },
          [2] = {
            ack = 8,
            verdict = "unhandled",
          },
        },
        views = {
          examplemod_parity = {
            [1] = {
              text = "Count",
              type = "value",
              value = 0,
            },
            [2] = {
              text = "Name",
              type = "value",
              value = "Bo",
            },
            [3] = {
              text = "Start",
              type = "value",
              value = "install",
            },
            [4] = {
              [1] = {
                on = "examplemod_parity.add",
                style = "go",
                text = "Add",
                type = "button",
              },
              [2] = {
                on = "examplemod_parity.ask",
                style = "danger",
                text = "Reset",
                type = "button",
              },
              type = "row",
            },
            [5] = {
              hint = "Name",
              on = "examplemod_parity.rename",
              type = "input",
              value = "Bo",
            },
            title = "Parity",
            type = "page",
          },
        },
      },
      messages = {
        [1] = {
          ack = 7,
          app = "examplemod_parity",
          msg = {
            data = "Bo",
            from = {
              app = "chat",
              kind = "phone",
              number = 77,
            },
            type = "examplemod_parity.name",
          },
          tree = "remote",
        },
        [2] = {
          ack = 8,
          app = "examplemod_parity",
          msg = {
            data = "Cy",
            from = {
              app = "chat",
              kind = "phone",
              number = 77,
            },
            type = "examplemod_parity.nope",
          },
          tree = "remote",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [8] = {
      did = {
        crashes = {
          [1] = {
            app = "examplemod_parity",
          },
        },
        effects = {},
        huds = {},
        logs = {},
        verdicts = {},
        views = {},
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "examplemod_parity.boom",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [9] = {
      did = {
        crashes = {},
        effects = {},
        huds = {},
        logs = {},
        verdicts = {},
        views = {
          examplemod_parity = {
            [1] = {
              text = "Count",
              type = "value",
              value = 0,
            },
            [2] = {
              text = "Name",
              type = "value",
              value = "",
            },
            [3] = {
              text = "Start",
              type = "value",
              value = "crash",
            },
            [4] = {
              [1] = {
                on = "examplemod_parity.add",
                style = "go",
                text = "Add",
                type = "button",
              },
              [2] = {
                on = "examplemod_parity.ask",
                style = "danger",
                text = "Reset",
                type = "button",
              },
              type = "row",
            },
            [5] = {
              hint = "Name",
              on = "examplemod_parity.rename",
              type = "input",
              value = "",
            },
            title = "Parity",
            type = "page",
          },
        },
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "app.open",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            start = "crash",
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [10] = {
      did = {
        crashes = {},
        effects = {
          [1] = {
            app = "examplemod_parity",
            effect = "me.items",
            query = {
              kind = "item",
              per_page = 8,
              search = "iron",
              sort = "name",
            },
            result = {
              type = "examplemod_parity.stocked",
            },
          },
          [2] = {
            app = "examplemod_parity",
            effect = "me.find",
            result = {
              type = "examplemod_parity.found",
            },
            what = "minecraft:iron_ingot",
          },
          [3] = {
            app = "examplemod_parity",
            effect = "me.status",
            result = {
              type = "examplemod_parity.status",
            },
          },
          [4] = {
            amount = 4,
            app = "examplemod_parity",
            effect = "me.plan",
            result = {
              type = "examplemod_parity.planned",
            },
            what = "minecraft:stick",
          },
          [5] = {
            app = "examplemod_parity",
            effect = "me.craft",
            plan = "p1",
            result = {
              type = "examplemod_parity.crafting",
            },
          },
          [6] = {
            app = "examplemod_parity",
            effect = "me.jobs",
            result = {
              type = "examplemod_parity.jobs",
            },
          },
          [7] = {
            app = "examplemod_parity",
            effect = "me.cancel",
            job = "j1",
          },
          [8] = {
            app = "examplemod_parity",
            effect = "me.watch",
            key = "iron",
            limit = {
              below = 64,
            },
            msg = {
              type = "examplemod_parity.low",
            },
            what = "minecraft:iron_ingot",
          },
          [9] = {
            app = "examplemod_parity",
            effect = "me.unwatch",
            key = "iron",
          },
        },
        huds = {},
        logs = {
          [1] = {
            app = "examplemod_parity",
            level = "info",
            text = "me true Base",
          },
        },
        verdicts = {},
        views = {},
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "examplemod_parity.stock",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [11] = {
      did = {
        crashes = {},
        effects = {},
        huds = {},
        logs = {
          [1] = {
            app = "examplemod_parity",
            level = "info",
            text = "stocked 1 Iron Ingot 12",
          },
          [2] = {
            app = "examplemod_parity",
            level = "info",
            text = "found minecraft:iron_ingot:0 12",
          },
          [3] = {
            app = "examplemod_parity",
            level = "info",
            text = "status Base 1000.5 100 4",
          },
          [4] = {
            app = "examplemod_parity",
            level = "info",
            text = "planned p1 1024 Iron Ingot 2",
          },
          [5] = {
            app = "examplemod_parity",
            level = "info",
            text = "crafting false no_cpu",
          },
          [6] = {
            app = "examplemod_parity",
            level = "info",
            text = "jobs 1 0.5",
          },
          [7] = {
            app = "examplemod_parity",
            level = "info",
            text = "low Iron Ingot 12",
          },
        },
        verdicts = {},
        views = {},
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            items = {
              [1] = {
                amount = 12,
                craftable = false,
                id = "minecraft:iron_ingot",
                key = "minecraft:iron_ingot:0",
                kind = "item",
                meta = 0,
                name = "Iron Ingot",
              },
            },
            ok = true,
            page = 0,
            pages = 1,
            total = 1,
            type = "examplemod_parity.stocked",
          },
          tree = "on",
        },
        [2] = {
          app = "examplemod_parity",
          msg = {
            entry = {
              amount = 12,
              craftable = false,
              id = "minecraft:iron_ingot",
              key = "minecraft:iron_ingot:0",
              kind = "item",
              meta = 0,
              name = "Iron Ingot",
            },
            ok = true,
            type = "examplemod_parity.found",
          },
          tree = "on",
        },
        [3] = {
          app = "examplemod_parity",
          msg = {
            cpus = {
              [1] = {
                busy = true,
                bytes = 65536,
                co_processors = 4,
                name = "Big",
              },
            },
            network = "Base",
            ok = true,
            power = {
              max = 2000.0,
              stored = 1000.5,
              usage = 3.25,
            },
            storage = {
              fluids = {
                bytes_total = 1000,
                bytes_used = 100,
                types_total = 63,
                types_used = 3,
              },
              items = {
                bytes_total = 1000,
                bytes_used = 100,
                types_total = 63,
                types_used = 3,
              },
            },
            type = "examplemod_parity.status",
          },
          tree = "on",
        },
        [4] = {
          app = "examplemod_parity",
          msg = {
            ok = true,
            plan = {
              amount = 4,
              bytes = 1024,
              id = "p1",
              missing = {
                [1] = {
                  amount = 2,
                  entry = {
                    amount = 12,
                    craftable = false,
                    id = "minecraft:iron_ingot",
                    key = "minecraft:iron_ingot:0",
                    kind = "item",
                    meta = 0,
                    name = "Iron Ingot",
                  },
                },
              },
              target = {
                amount = 0,
                craftable = false,
                id = "minecraft:stick",
                key = "minecraft:stick:0",
                kind = "item",
                meta = 0,
                name = "Stick",
              },
              uses = {},
            },
            type = "examplemod_parity.planned",
          },
          tree = "on",
        },
        [5] = {
          app = "examplemod_parity",
          msg = {
            ok = false,
            reason = "no_cpu",
            type = "examplemod_parity.crafting",
          },
          tree = "on",
        },
        [6] = {
          app = "examplemod_parity",
          msg = {
            jobs = {
              [1] = {
                amount = 4,
                job = "j1",
                progress = 0.5,
                target = {
                  amount = 12,
                  craftable = false,
                  id = "minecraft:iron_ingot",
                  key = "minecraft:iron_ingot:0",
                  kind = "item",
                  meta = 0,
                  name = "Iron Ingot",
                },
              },
            },
            ok = true,
            type = "examplemod_parity.jobs",
          },
          tree = "on",
        },
        [7] = {
          app = "examplemod_parity",
          msg = {
            entry = {
              amount = 12,
              craftable = false,
              id = "minecraft:iron_ingot",
              key = "minecraft:iron_ingot:0",
              kind = "item",
              meta = 0,
              name = "Iron Ingot",
            },
            type = "examplemod_parity.low",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
    [12] = {
      did = {
        crashes = {
          [1] = {
            app = "examplemod_parity",
          },
        },
        effects = {
          [1] = {
            app = "examplemod_parity",
            effect = "me.watch",
            key = "iron",
            limit = {
              below = 64,
            },
            msg = {
              type = "examplemod_parity.low",
            },
            what = "minecraft:iron_ingot",
          },
          [2] = {
            app = "examplemod_parity",
            effect = "me.watch",
            key = "iron",
            limit = {
              above = 999,
            },
            msg = {
              type = "examplemod_parity.low",
            },
            what = "minecraft:iron_ingot",
          },
          [3] = {
            app = "examplemod_parity",
            effect = "me.watch",
            limit = {
              below = 1000,
            },
            msg = {
              type = "examplemod_parity.low",
            },
            what = "fluid:water",
          },
        },
        huds = {},
        logs = {},
        verdicts = {},
        views = {},
      },
      messages = {
        [1] = {
          app = "examplemod_parity",
          msg = {
            type = "examplemod_parity.watches",
          },
          tree = "on",
        },
      },
      snapshot = {
        apps = {
          examplemod_parity = {
            notices = {},
            seq = 1,
            uses = {
              me = true,
              net = true,
              notify = true,
            },
            watches = {
              count = 0,
              keys = {},
            },
          },
        },
        foreground = "examplemod_parity",
        limits = {
          digits = 6,
          message = 4096,
          text = 256,
        },
        me = {
          network = "Base",
          watches = 2,
        },
        number = 1234,
        rooted = false,
        signal = {
          level = 4,
          name = "max",
        },
        storage = {
          apps = 0,
          capacity = 4096,
        },
        time = 6000,
      },
    },
  },
  system = {
    app = {
      [1] = "start",
      [2] = "open",
      [3] = "close",
      [4] = "back",
      [5] = "key",
      [6] = "failed",
      [7] = "allowed",
    },
    apps = {
      [1] = "changed",
    },
    calls = {
      [1] = "incoming",
      [2] = "changed",
      [3] = "key",
    },
    contacts = {
      [1] = "changed",
    },
    history = {
      [1] = "changed",
    },
    me = {
      [1] = "connected",
      [2] = "disconnected",
      [3] = "job",
    },
    mod = {},
    phone = {
      [1] = "signal",
    },
    settings = {
      [1] = "changed",
    },
    store = {
      [1] = "changed",
    },
  },
  widgets = {
    appicon = {
      children = false,
      fields = {
        app = "app",
        key = "key",
        size = {
          [1] = "small",
          [2] = "medium",
          [3] = "large",
        },
      },
      hud = false,
      required = {
        [1] = "app",
      },
      screen = true,
    },
    badge = {
      children = false,
      fields = {
        glyph = {
          [1] = "phone",
          [2] = "contacts",
          [3] = "recent",
          [4] = "signal",
          [5] = "settings",
          [6] = "store",
          [7] = "app",
          [8] = "add",
          [9] = "camera",
          [10] = "rear",
          [11] = "cross",
          [12] = "back",
          [13] = "network",
          [14] = "notify",
          [15] = "missed",
          [16] = "incoming",
          [17] = "outgoing",
          [18] = "block",
        },
        key = "key",
        text = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
      },
      hud = true,
      required = {},
      screen = true,
    },
    bars = {
      children = false,
      fields = {
        big = "bool",
        key = "key",
        level = "level",
        word = "bool",
      },
      hud = true,
      required = {
        [1] = "level",
      },
      screen = true,
    },
    big = {
      children = false,
      fields = {
        key = "key",
        sub = "text",
        text = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
      },
      hud = false,
      required = {
        [1] = "text",
      },
      screen = true,
    },
    button = {
      children = false,
      fields = {
        enabled = "bool",
        glyph = {
          [1] = "phone",
          [2] = "contacts",
          [3] = "recent",
          [4] = "signal",
          [5] = "settings",
          [6] = "store",
          [7] = "app",
          [8] = "add",
          [9] = "camera",
          [10] = "rear",
          [11] = "cross",
          [12] = "back",
          [13] = "network",
          [14] = "notify",
          [15] = "missed",
          [16] = "incoming",
          [17] = "outgoing",
          [18] = "block",
        },
        key = "key",
        on = "message",
        progress = "fraction",
        style = {
          [1] = "plain",
          [2] = "go",
          [3] = "warn",
          [4] = "danger",
          [5] = "on",
          [6] = "flat",
          [7] = "key",
        },
        text = "text",
      },
      hud = false,
      required = {
        [1] = "on",
      },
      screen = true,
    },
    chart = {
      children = false,
      fields = {
        key = "key",
        kind = {
          [1] = "line",
          [2] = "bar",
        },
        max = "number",
        min = "number",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
        values = "values",
      },
      hud = false,
      required = {
        [1] = "values",
      },
      screen = true,
    },
    choice = {
      children = false,
      fields = {
        columns = "count",
        enabled = "bool",
        key = "key",
        on = "message",
        options = "options",
        value = "short",
      },
      hud = false,
      required = {
        [1] = "options",
        [2] = "on",
      },
      screen = true,
    },
    column = {
      children = true,
      fields = {
        key = "key",
      },
      hud = true,
      required = {},
      screen = true,
    },
    control = {
      children = false,
      fields = {
        enabled = "bool",
        glyph = {
          [1] = "phone",
          [2] = "contacts",
          [3] = "recent",
          [4] = "signal",
          [5] = "settings",
          [6] = "store",
          [7] = "app",
          [8] = "add",
          [9] = "camera",
          [10] = "rear",
          [11] = "cross",
          [12] = "back",
          [13] = "network",
          [14] = "notify",
          [15] = "missed",
          [16] = "incoming",
          [17] = "outgoing",
          [18] = "block",
        },
        key = "key",
        keys = "keys",
        large = "bool",
        on = "message",
        style = {
          [1] = "plain",
          [2] = "go",
          [3] = "warn",
          [4] = "danger",
          [5] = "on",
          [6] = "flat",
          [7] = "key",
        },
        text = "text",
        value = "bool",
      },
      hud = false,
      required = {
        [1] = "glyph",
        [2] = "on",
      },
      screen = true,
    },
    display = {
      children = false,
      fields = {
        cursor = "bool",
        key = "key",
        text = "text",
      },
      hud = false,
      required = {},
      screen = true,
    },
    divider = {
      children = false,
      fields = {
        key = "key",
      },
      hud = false,
      required = {},
      screen = true,
    },
    duration = {
      children = false,
      fields = {
        key = "key",
        minutes = "number",
      },
      hud = false,
      required = {
        [1] = "minutes",
      },
      screen = true,
    },
    entry = {
      children = false,
      fields = {
        action = "action",
        app = "app",
        badge = "badge",
        bars = "level",
        chevron = "bool",
        chip = "short",
        count = "count",
        enabled = "bool",
        glyph = {
          [1] = "phone",
          [2] = "contacts",
          [3] = "recent",
          [4] = "signal",
          [5] = "settings",
          [6] = "store",
          [7] = "app",
          [8] = "add",
          [9] = "camera",
          [10] = "rear",
          [11] = "cross",
          [12] = "back",
          [13] = "network",
          [14] = "notify",
          [15] = "missed",
          [16] = "incoming",
          [17] = "outgoing",
          [18] = "block",
        },
        inline = "text",
        item = "item",
        key = "key",
        menu = "menu",
        on = "message",
        padded = "bool",
        player = "player",
        sub = "text",
        sub_tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
        text = "text",
      },
      hud = false,
      required = {
        [1] = "text",
      },
      screen = true,
    },
    face = {
      children = false,
      fields = {
        key = "key",
        player = "player",
        text = "text",
      },
      hud = true,
      required = {
        [1] = "player",
      },
      screen = true,
    },
    grid = {
      children = true,
      fields = {
        columns = "count",
        key = "key",
      },
      hud = false,
      required = {},
      screen = true,
    },
    heading = {
      children = false,
      fields = {
        key = "key",
        text = "text",
      },
      hud = false,
      required = {
        [1] = "text",
      },
      screen = true,
    },
    hud = {
      children = true,
      fields = {
        anchor = {
          [1] = "top_left",
          [2] = "top_right",
          [3] = "bottom_left",
          [4] = "bottom_right",
          [5] = "corner",
          [6] = "hotbar_right",
          [7] = "hotbar_above",
        },
        border = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
          [8] = "none",
        },
        key = "key",
        when = {
          [1] = "carried",
          [2] = "held",
        },
      },
      hud = true,
      required = {},
      screen = false,
    },
    image = {
      children = false,
      fields = {
        key = "key",
        rows = "rows",
        scale = "count",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
      },
      hud = true,
      required = {
        [1] = "rows",
      },
      screen = true,
    },
    input = {
      children = false,
      fields = {
        enabled = "bool",
        hint = "text",
        key = "key",
        kind = {
          [1] = "text",
          [2] = "number",
          [3] = "search",
        },
        on = "message",
        value = "text",
      },
      hud = false,
      required = {
        [1] = "on",
      },
      screen = true,
    },
    item = {
      children = false,
      fields = {
        item = "item",
        key = "key",
        text = "text",
        value = "text",
      },
      hud = true,
      required = {
        [1] = "item",
      },
      screen = true,
    },
    keycap = {
      children = false,
      fields = {
        bind = {
          [1] = "phone",
          [2] = "sneak",
        },
        key = "key",
      },
      hud = true,
      required = {
        [1] = "bind",
      },
      screen = false,
    },
    link = {
      children = false,
      fields = {
        enabled = "bool",
        key = "key",
        on = "message",
        text = "text",
      },
      hud = false,
      required = {
        [1] = "text",
        [2] = "on",
      },
      screen = true,
    },
    list = {
      children = true,
      fields = {
        key = "key",
        paged = "bool",
        rows = "count",
      },
      hud = false,
      required = {},
      screen = true,
    },
    meter = {
      children = false,
      fields = {
        key = "key",
        text = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
        value = "fraction",
      },
      hud = false,
      required = {},
      screen = true,
    },
    page = {
      children = true,
      fields = {
        bar = "bool",
        foot = "widgets",
        key = "key",
        title = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
      },
      hud = false,
      required = {},
      screen = true,
    },
    pager = {
      children = false,
      fields = {
        enabled = "bool",
        key = "key",
        on = "message",
        page = "count",
        pages = "count",
      },
      hud = false,
      required = {
        [1] = "pages",
        [2] = "on",
      },
      screen = true,
    },
    progress = {
      children = false,
      fields = {
        key = "key",
        text = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
        value = "fraction",
      },
      hud = true,
      required = {},
      screen = true,
    },
    row = {
      children = true,
      fields = {
        gap = "count",
        key = "key",
      },
      hud = true,
      required = {},
      screen = true,
    },
    section = {
      children = true,
      fields = {
        key = "key",
        text = "text",
      },
      hud = false,
      required = {},
      screen = true,
    },
    share = {
      children = false,
      fields = {
        image = "rows",
        key = "key",
        label = "text",
        text = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
        value = "fraction",
      },
      hud = false,
      required = {
        [1] = "text",
      },
      screen = true,
    },
    slider = {
      children = false,
      fields = {
        enabled = "bool",
        key = "key",
        max = "number",
        min = "number",
        on = "message",
        step = "number",
        text = "text",
        value = "number",
      },
      hud = false,
      required = {
        [1] = "min",
        [2] = "max",
        [3] = "on",
      },
      screen = true,
    },
    space = {
      children = false,
      fields = {
        key = "key",
        size = "count",
      },
      hud = false,
      required = {},
      screen = true,
    },
    stepper = {
      children = false,
      fields = {
        enabled = "bool",
        key = "key",
        max = "number",
        min = "number",
        on = "message",
        step = "number",
        text = "text",
        value = "number",
      },
      hud = false,
      required = {
        [1] = "min",
        [2] = "max",
        [3] = "on",
      },
      screen = true,
    },
    tabs = {
      children = false,
      fields = {
        enabled = "bool",
        key = "key",
        on = "message",
        options = "options",
        value = "short",
      },
      hud = false,
      required = {
        [1] = "options",
        [2] = "on",
      },
      screen = true,
    },
    text = {
      children = false,
      fields = {
        align = {
          [1] = "left",
          [2] = "center",
          [3] = "right",
        },
        key = "key",
        small = "bool",
        text = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
      },
      hud = true,
      required = {
        [1] = "text",
      },
      screen = true,
    },
    time = {
      children = false,
      fields = {
        at = "number",
        key = "key",
        style = {
          [1] = "ago",
          [2] = "clock",
        },
      },
      hud = false,
      required = {
        [1] = "at",
      },
      screen = true,
    },
    toggle = {
      children = false,
      fields = {
        enabled = "bool",
        key = "key",
        on = "message",
        padded = "bool",
        sub = "text",
        text = "text",
        value = "bool",
      },
      hud = false,
      required = {
        [1] = "text",
        [2] = "on",
      },
      screen = true,
    },
    value = {
      children = false,
      fields = {
        key = "key",
        text = "text",
        tone = {
          [1] = "plain",
          [2] = "dim",
          [3] = "good",
          [4] = "info",
          [5] = "warn",
          [6] = "bad",
          [7] = "accent",
        },
        value = "text",
      },
      hud = true,
      required = {
        [1] = "text",
      },
      screen = true,
    },
    video = {
      children = false,
      fields = {
        key = "key",
      },
      hud = true,
      required = {},
      screen = true,
    },
  },
}
