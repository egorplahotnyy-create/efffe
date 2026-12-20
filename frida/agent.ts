// Hello Neighbor (Unity IL2CPP, Android) — функции для меню.
// Запуск: см. TUTORIAL.md. Требует frida-il2cpp-bridge:  frida-compile / frida -U -f <package> -l _agent.js
// ВАЖНО: имена классов/методов ниже — настройки (CONFIG). Их нужно сверить с дампом вашей версии игры
// (команда  dumpClasses()  в консоли Frida выведет все подходящие названия).
import "frida-il2cpp-bridge";

const CONFIG = {
  menuHost: "127.0.0.1", menuPort: 38400,
  assembly: "Assembly-CSharp",
  neighborClass: "Neighbor",        // класс соседа        (проверить по дампу!)
  playerClass: "Player",            // класс игрока        (проверить по дампу!)
  playerUpdate: "Update",           // метод, вызываемый каждый кадр у игрока
  killMethods: ["Die", "Kill", "Caught", "GameOver"], // методы «поймали/умер»; те, что найдены, блокируются
};
const state = { esp: false, god: false, noclip: false, speed: 6 };

function dumpClasses() {
  Il2Cpp.perform(() => {
    for (const img of Il2Cpp.domain.assemblies.map(a => a.image))
      for (const k of img.classes) if (/neighbor|enemy|player|fps|character|caught|die|kill/i.test(k.name))
        console.log(`${img.name} :: ${k.name}`);
  });
}
(globalThis as any).dumpClasses = dumpClasses;

Il2Cpp.perform(() => {
  const asm = Il2Cpp.domain.assembly(CONFIG.assembly).image;
  const core = Il2Cpp.domain.assembly("UnityEngine.CoreModule").image;
  const Camera = core.class("UnityEngine.Camera");
  const Transform = core.class("UnityEngine.Transform");
  const Vector3 = core.class("UnityEngine.Vector3");
  const CC = core.class("UnityEngine.CharacterController");
  const Time = core.class("UnityEngine.Time");

  // ---- связь с меню -------------------------------------------------------
  const Socket = Java.use("java.net.Socket");
  const BufferedReader = Java.use("java.io.BufferedReader");
  const InputStreamReader = Java.use("java.io.InputStreamReader");
  const PrintWriter = Java.use("java.io.PrintWriter");
  let out: any = null;
  Java.performNow(() => {
    const t = Java.use("java.lang.Thread");
    const Runnable = Java.registerClass({ name: "hn.Conn", implements: [Java.use("java.lang.Runnable")], methods: {
      run() {
        for (;;) {
          try {
            const s = Socket.$new(CONFIG.menuHost, CONFIG.menuPort);
            out = PrintWriter.$new(s.getOutputStream(), true);
            const r = BufferedReader.$new(InputStreamReader.$new(s.getInputStream()));
            for (let l = r.readLine(); l !== null; l = r.readLine()) {
              for (const kv of String(l).split(";")) {
                const [k, v] = kv.split("=");
                if (k === "speed") state.speed = parseFloat(v); else (state as any)[k] = v === "1";
              }
            }
          } catch (e) {}
          out = null; t.sleep(1500);
        }
      } } });
    t.$new(Runnable.$new()).start();
  });

  // ---- бессмертие ---------------------------------------------------------
  for (const cls of asm.classes) for (const name of CONFIG.killMethods) {
    const m = cls.tryMethod(name);
    if (m && cls.name !== CONFIG.neighborClass && m.returnType.name === "System.Void") {
      m.implementation = function (...a: any[]) { if (state.god) return; return (this as any).method(name).invoke(...a); };
      console.log("[god] hook " + cls.name + "." + name);
    }
  }

  // ---- каждый кадр: noclip + ESP ------------------------------------------
  const player = asm.class(CONFIG.playerClass);
  const upd = player.method(CONFIG.playerUpdate);
  upd.implementation = function (...a: any[]) {
    const ret = (this as any).method(CONFIG.playerUpdate).invoke(...a);
    try {
      const cam = Camera.method<Il2Cpp.Object>("get_main").invoke();
      const ct = cam.method<Il2Cpp.Object>("get_transform").invoke();
      const me = (this as Il2Cpp.Object).method<Il2Cpp.Object>("get_transform").invoke();

      if (state.noclip) {
        // отключаем коллизию CharacterController и двигаем вдоль взгляда камеры
        const ctrl = (this as Il2Cpp.Object).method<Il2Cpp.Object>("GetComponent", 1)
          .inflate(CC).invoke();
        if (!ctrl.isNull()) ctrl.method("set_enabled").invoke(false);
        const fwd = ct.method<Il2Cpp.ValueType>("get_forward").invoke();
        const pos = me.method<Il2Cpp.ValueType>("get_position").invoke();
        const dt = Time.method<number>("get_deltaTime").invoke();
        const sp = state.speed * dt;
        // двигаем вперёд при ненулевом вводе (Input.GetAxis("Vertical"))
        const Input = Il2Cpp.domain.assembly("UnityEngine.InputLegacyModule").image.class("UnityEngine.Input");
        const v = Input.method<number>("GetAxis").invoke(Il2Cpp.string("Vertical"));
        const nx = pos.field<number>("x").value + fwd.field<number>("x").value * sp * v;
        const ny = pos.field<number>("y").value + fwd.field<number>("y").value * sp * v;
        const nz = pos.field<number>("z").value + fwd.field<number>("z").value * sp * v;
        pos.field<number>("x").value = nx; pos.field<number>("y").value = ny; pos.field<number>("z").value = nz;
        me.method("set_position").invoke(pos);
      } else {
        const ctrl = (this as Il2Cpp.Object).method<Il2Cpp.Object>("GetComponent", 1).inflate(CC).invoke();
        if (!ctrl.isNull()) ctrl.method("set_enabled").invoke(true);
      }

      if (state.esp && out) {
        const ns = Il2Cpp.gc.choose(asm.class(CONFIG.neighborClass));
        if (ns.length) {
          const nt = ns[0].method<Il2Cpp.Object>("get_transform").invoke();
          const p = nt.method<Il2Cpp.ValueType>("get_position").invoke();
          const sc = cam.method<Il2Cpp.ValueType>("WorldToScreenPoint", 1).invoke(p);
          const visible = sc.field<number>("z").value > 0 ? 1 : 0;
          out.println(`N ${sc.field<number>("x").value} ${sc.field<number>("y").value} ${visible}`);
        }
      }
    } catch (e) { /* не ломаем игру */ }
    return ret;
  };
  console.log("[hn] готово");
});
