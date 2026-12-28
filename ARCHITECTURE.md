# ARCHITECTURE.md — AI Companion Mod

Tek modül Fabric modu; MC 1.21.1 kaynakları resmî **Mojang mappings** ile yazılır.
`CompanionPlayer` bir **orkestra şefidir**: içinde iş mantığı yoktur,
yalnızca `CompanionModule` zincirini sırayla çalıştırır. Modüller birbirini doğrudan çağırmaz;
çakışmaları önlemek için `CompanionBlackboard` üzerinden haberleşir.

## Paket Yapısı
```
com.povrax.aicompanion
├── AiCompanionMod.java          # komut, JOIN senkronizasyonu ve tick olayları
├── core
│   ├── CompanionPlayer.java     # ServerPlayer alt sınıfı + pipeline conductor
│   ├── CompanionModule.java     # modül arayüzü: tick(blackboard, player)
│   ├── CompanionBlackboard.java # ortak durum (busyWithCombat, state, hedef, ...)
│   ├── CompanionManager.java    # isim/UUID kaydı ve AI pipeline
│   ├── CompanionLifeCycle.java # hasar/ölüm durumu ve kesin server-tick kaldırımı
│   ├── CompanionPersistentState.java # companion-only stats/advancements
│   ├── CompanionDamageController.java # projectile real-hit/i-frame gate and effect suppression
│   ├── CompanionFallController.java # server-player fall-damage movement bridge
│   ├── CompanionModelPreference.java # loader-neutral slim preference and read-only texture metadata
│   └── CompanionDebugEvents.java # loader-neutral log/frame events; no client imports
├── client
│   ├── AiCompanionClientMod.java # F9 keybinding + AFTER_TRANSLUCENT registration
│   ├── CompanionDebugScreen.java # persistent, non-pausing draggable debug window
│   ├── CompanionConsoleScreen.java # double-F9 translucent curtain + Copy/Clear
│   ├── CompanionDebugLog.java # bounded thread-safe client log buffer
│   ├── CompanionLogView.java # shared bottom-anchored log scrolling calculations
│   ├── CompanionDebugBridge.java # immutable client snapshots and 64-point trails
│   ├── DebugKeyHandler.java # single/double-F9 state machine (400 ms)
│   ├── DebugWorldRenderer.java # camera-relative hitboxes/routes/trails/view rays
│   └── mixin
│       └── PlayerInfoMixin.java # client-only PlayerSkin model override
├── spawn
│   ├── CompanionSpawner.java    # async spawn, profil senkronizasyonu ve yaşam döngüsü
│   ├── CompanionNetwork.java    # private no-socket connection ve packet-discarding listener
│   ├── CompanionSkin.java       # Mojang profil/texture lookup + appearance-only updates
│   ├── CompanionAppearance.java # PlayerInfo remove/update ve entity re-tracking
│   └── CompanionEquipment.java  # companion-only non-empty equipment packet broadcast
├── navigation
│   ├── FollowModule.java        # takip, finished-route fallback, yakın mesafe ve su/elytra orchestration
│   ├── FollowPathController.java # 48-block immutable route/steering snapshot owner
│   ├── CompanionPathExecutor.java # active pathIndex, node-center transitions and air-lock retention
│   ├── PathExecutorGeometry.java # pure node tolerance, transition and route-threshold calculations
│   ├── FollowProximityController.java # close-range hysteresis, damping ve soft yaw
│   ├── FollowTraversal.java     # water exit/climb, waterline pitch ve elytra decisions
│   ├── PreJumpController.java   # step/parkour jump ve sprint kararları
│   ├── AirControlController.java # take-off yaw kilidi + reverse-throttle air braking
│   ├── FollowRotation.java      # bounded follow yaw/pitch rotation
│   ├── HazardEvaluator.java     # hitbox-margin hazard/drop/düz rota kontrolleri
│   ├── LocalAStarPathfinder.java# start-centered budgeted async lokal A* snapshot'ları
│   ├── AStarMovementCosts.java  # exact 20 TPS cost table + distanceToTicks + clamped goal
│   ├── VoxelWorldCache.java     # immutable 2-bit/voxel snapshot; world thread ayrımı
│   ├── KinodynamicMovementGraph.java # 3D kinodynamic ve sınırlı parkour transition'ları
│   ├── ThetaStarSearch.java     # coefficient-specific bestSoFar + graph-step-only routes
│   ├── ThetaStarPathfinder.java # async direct <=40-block goals and 24-block segment requests
│   ├── SprintJumpSimulator.java # tick-based sprint/jump/air-brake simulation
│   ├── PurePursuitSteering.java # lookahead, whiskers ve unstuck recovery
│   ├── SwarmFlowField.java      # voxel BFS flow field fallback'i
│   └── BoidsSeparation.java     # 0.8-block horizontal swarm separation
├── command
│   ├── CompanionCommand.java    # spawn, appearance, follow, list ve kill komutları
│   └── CompanionTargets.java    # kayıtlı string target + selector çözümü + filtreli öneriler
└── mixin
    ├── PlayerListMixin.java     # global PlayerList stats/advancement kayıtlarını atlar
    └── LivingEntityMixin.java   # companion equipment broadcast yolunu replace eder
```

Mixin resources: `aicompanion.mixins.json` common mixin'leri, `aicompanion.client.mixins.json`
ise yalnızca client `PlayerInfoMixin`'i kendi paketinde kaydeder.

## Sınıf Sorumlulukları (1 satır)
- **AiCompanionMod** — komutu, gerçek oyuncunun JOIN profil senkronizasyonunu ve tick hook'larını kaydeder.
- **CompanionDebugEvents** — Common/navigation kodu client sınıfı import etmeden log ve immutable frame event'leri yayınlar; client yalnız consumer kaydeder.
- **AiCompanionClientMod / DebugKeyHandler** — F9 tek/çift basış state machine'i (400 ms), keybinding,
  `AFTER_TRANSLUCENT` renderer ve client-only HUD callback kaydını yönetir. Single F9 cycles closed → focused DEBUG →
  unfocused live DEBUG HUD → focused DEBUG. Double F9 enters focused CONSOLE from closed/DEBUG, releases focused
  CONSOLE to a live HUD, and re-enters focused CONSOLE from playing/HUD. `[X]`/focused `ESC` fully hides the overlay.
- **CompanionDebugScreen / CompanionConsoleScreen / CompanionLogView** — Non-pausing draggable/resizable windows
  with `[X]` controls and persistent unfocused HUD layers. Both log views use scissor clipping,
  `font.plainSubstrByWidth(...)` truncation, bottom-relative `scrollOffset`, wheel scrolling and a thin right scrollbar;
  offset zero keeps new logs at the bottom.
- **CompanionDebugBridge / DebugWorldRenderer** — Client-only immutable snapshot and client-tick 64 tick trail copy;
  camera-relative hitbox, route, trail and view-ray drawing uses `bufferSource()`, `RenderType.lines()` and
  `LevelRenderer.renderLineBox`, followed by `endBatch(RenderType.lines())`. Blend factors, depth test/mask,
  blend enable and line width are restored; routes use 4.0 width. Oyuncu modu yerel oyuncuyu kullanır.
- **CompanionModule** — `tick(blackboard, player)` sözleşmesi; her modül tek yetenek.
- **CompanionBlackboard** — Modüller arası paylaşılan durum (busyWithCombat, state, target, followRange…).
- **CompanionManager** — Companion'ları isim/UUID ile tutar ve AI pipeline'ını çalıştırır.
- **CompanionLifeCycle** — Hasar işaretini, ölüm kilidini ve 20 server-tick'lik kaldırım zamanlamasını yönetir.
- **CompanionPlayer** — `ServerPlayer` alt sınıfı; her AI tick'inde modülleri sırayla çağırır.
- **CompanionDamageController** — `ThrowableItemProjectile` için önceki i-frame `>10` ise reddeder; `<=10` ise
  positive-damage vanilla yolunu korur. `Player.hurt()`'un reddettiği `0.0F` snowball/egg dalında yalnız hurt
  animation, nearby packet, `PLAYER_HURT` sound, velocity-directed knockback ve blackboard kaydı uygulanır.
  Non-projectile vanilla cooldown branch'i değişmez.
- **CompanionFallController** — `travel()` etrafında başlangıç pozisyonunu snapshot'lar ve canlı server
  companion için gerçek hareket delta'sıyla `doCheckFallDamage(...)` çağrısı yapar. `ServerPlayer.checkFallDamage()`
  entity move sırasında boş olduğu için fall-distance accumulation, landing reset ve damage aynı vanilla
  server-player yolundan geçer; explicit ikinci hasar çağrısı yoktur.
- **CompanionModelPreference** — `aicompanion:slim` profil tercihini loader-safe biçimde okur/yazar ve
  Mojang texture metadata'sını yalnızca okur; imzalı texture `value`/`signature` alanlarını değiştirmez.
- **PlayerInfoMixin** — Client-only `PlayerInfo.getSkin()` dönüşünde yalnız `PlayerSkin.Model` değerini
  SLIM/WIDE yapar; texture, cape, elytra ve secure kayıtlarını aynı record alanlarıyla korur.
- **CompanionPersistentState** — Companion için kalıcı dosya yazmayan stats/advancement nesneleri üretir.
- **PlayerListMixin** — Yalnızca `CompanionPlayer` için global stats/advancement map kayıtlarını atlar; gerçek oyuncularda vanilla davranışı değişmez.
- **CompanionSpawner** — Async spawn'ı, profil senkronizasyonunu, blok çarpışmasını ve cleanup'i orchestrate eder.
- **CompanionNetwork** — Private no-socket connection ve companion'a adreslenen paketleri discard eden listener'ı yönetir.
- **CompanionSkin** — Bağımsız UUID profili hazırlar; `changemodel` yalnız companion tercihini günceller,
  imzalı texture property'sini byte-for-byte korur; isim/UUID ve gerçek oyuncu profili değiştirmez.
- **CompanionAppearance** — Appearance değişiminde aynı dimension'daki gerçek viewer'lara PlayerInfo remove/update gönderir ve entity tracking'i yeniler.
- **FollowModule / FollowPathController** — 48-block collision snapshots with vertical radius `12`, asynchronous pending-state exposure and owner rebinding/knockback yielding. `CompanionPathExecutor` owns active routes and node-by-node inputs; Pure Pursuit (`1.15` look-ahead) is only a fallback when the executor does not own a route. A finished executor route no longer triggers an `ownsRoute()` input stop: flow fallback remains available while its replacement is requested. An empty collider-blocked route stops inputs without cancelling the search. `FollowProximityController` retains its 2.5/3.2-block hold, damping and soft yaw.
- **CompanionPathExecutor / PathExecutorGeometry** — Active `pathIndex` starts at the first route node. Normal advancement uses inclusive `±0.65` center tolerance; `alignStart` and `traverse` target `next`, never backtrack to `current`. Only a non-last grounded `TRAVERSE` node with increasing distance `<1.1` is treated as overshoot and advances `pathIndex`; `ASCEND`, `DESCEND`, `PARKOUR`, pre-jump and air-lock policies remain protected. `safeToCancel` prevents unsafe route resets. New requests require target movement `>3.5` blocks, companion deviation `>2.5` blocks, or a finished route beyond the proximity exit distance `3.2`. Collision fallback steers to `next.getBottomCenter()` with geometry-checked pre-jump decisions.
- **FollowTraversal** — Water sprint is disabled and no velocity multiplier is added. Higher-target exits inspect `ahead` and `ahead.below()` collision shapes up to `1.25` above or below water, horizontal collision holds jumping, and `BlockTags.CLIMBABLE` climbing plus waterline/elytra decisions are preserved.
- **PreJumpController** — Düz 3 blok geçişinde start center `<0.70` threshold'ını, 2–3 blok ascent'te immediate parkour jump'ı ve diğer geçişlerde sprint+jump kararını uygular.
  `SprintJumpSimulator` safe result'ını kullanır; 1–2 tick pending run-up route/input stop'ta iptal edilir.
  Jump decision'larında `AirControlController` take-off yaw kilidini başlatır.
- **AirControlController** — Hava ve su dışındaki locked state'te sabit yaw + `throttle = -1` input uygular;
  locked state ve take-off yaw `CompanionBlackboard` üzerinde paylaşılır; landing/water/cancel durumunda kilidi kaldırır.
  **FollowRotation** bounded follow rotation'ını ayrı tutar.
- **HazardEvaluator** — Lava, fire, magma ve cactus için hitbox-margin kontrolü; >3 blok düşüş ve düz rota doğrulaması yapar.
- **LocalAStarPathfinder** — Başlangıç çevresinde ±14 yatay/±5 dikey, en fazla 25.000 blok snapshot ve 2.000 node bütçesiyle asynchronous A* çalıştırır; uzak hedefe 12–14-block temporary goal seçer ve gerektiğinde en iyi noda kadar kısmi yol döndürür. World access async thread'e taşımaz.
- **AStarMovementCosts** — Verilen yedi 20 TPS hareket maliyetini, `WALK_OFF_EDGE`, `JUMP_PENALTY` ve
  verilen decaying `distanceToTicks` formülünü exact double cost olarak uygular; water/climbable/magma snapshot'larını kullanır.
- **VoxelWorldCache** — Server-thread snapshot'ını dört voxeli bir byte'ta 2-bit paketler ve her voxel için collision Y bounds saklar; async search Level referansı tutmaz. `floorTopY`, unjumpable-wall and body-clearance decisions use only captured collision geometry.
- **KinodynamicMovementGraph** — 3D standable nodes, collision-aware `floorTopY`/passable checks, the `1.05` unjumpable-wall limit, 1.80-body clearance, 2–3 blok parkour/ascent, destination+dir feet/head safety ve `+3.5` wall penalty uygular.
- **ThetaStarSearch / ThetaStarPathfinder** — Yedi coefficient için ayrı `bestSoFar[i]`, `score = h + g / COEFFICIENTS[i]` ve `MIN_IMPROVEMENT = 0.01`; `MAX_EXPANSIONS = 3000`, 48-block radius ve async search korur. Returned routes contain only collision-checked graph steps; `smooth()` and any-angle parent relaxation are disabled. The full 3D target distance `<=40` blocks uses the actual standable `goal` directly; only farther targets select a standable `24`-block segment candidate. The standalone LOS helper samples every `0.25` block with center plus four horizontal corner checks at `0.48` and flat standable validation, but is not used to shortcut routes; segment `oy` searches `-6..+6`.
- **SprintJumpSimulator** — Verilen friction/acceleration/gravity/jump sabitleriyle tick-based simulation; `0.85/1.0/1.15` speed margins, bonk/fall checks, `throttle = -1` air brake ve 1–2 tick run-up dener.
- **PurePursuitSteering** — `LOOK_AHEAD_BLOCKS = 1.15`, center/left/right whiskers ve 15-tick stuck sonrası 20-tick recovery sağlar.
- **SwarmFlowField / BoidsSeparation** — Voxel BFS flow fallback'i ve aynı level companion'lar arasında 0.8-block horizontal separation uygular.
- **CompanionEquipment / LivingEntityMixin** — Boş equipment değişikliği için packet göndermez; companion armor/hand değişikliklerini aynı dimension'daki gerçek viewer'lara broadcast eder.
- **CompanionTargets** — Anonim `ArgumentType` yerine kayıtlı `StringArgumentType.string()` girdisi ve selector tablosuyla tırnaksız `@a/@e/@p/@n/@r/@s`, quoted isim ve ownership/permission filtreli çözüm/öneri sağlar.
- **CompanionCommand** — Spawn, hedefli follow/kill, `changeskin`, `changemodel wide|slim` ve yalnızca kendi companion'larını gösteren `list` komutlarını sağlar; selector literal'ları target argument'ın sibling'idir.

## Önemli Tasarım Kararları
- Companion global **`PlayerList.players` / `playersByUUID`'a eklenmez**. `ServerLevel.addNewPlayer(...)`
  entity manager, chunk tracking ve level player collection'ını kullanır; gerçek oyuncu oturumu oluşturmaz.
- `ServerPlayer` süper constructor'ı stats ve advancements için `PlayerList` çağırır. Bu iki metoda
  `PlayerListMixin` HEAD enjeksiyonu yapılır; companion için global private map'lere yazılmaz.
  `CompanionPersistentState` boş bir `ServerAdvancementManager` ve companion-specific, hiçbir zaman
  oluşturulmayan dosya yolları kullanır; stats/advancement save, award/revoke ve flush işlemlerini devre dışı bırakır.
  Sonradan yapılan lookup'lar `ServerPlayer.getStats()/getAdvancements()` ile aynı nesneleri döndürür.
- Spawn sırası: mevcut gerçek viewer'lara `ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(...)`
  → `ServerLevel.addNewPlayer(...)` → `CompanionManager.register(...)`.
- Companion'ın private `DiscardConnection` ve `CompanionPacketListener` sınıfları yalnızca public
  vanilla metotlarını override eder. Netty channel'a, private alanlara veya Forge-only `channel()`
  accessor'ına erişilmez; companion'a adreslenen paketler discard edilir.
- Tick ayrımı bytecode ile doğrulandı: `Player.isAlwaysTicking()` true olduğu için level entity callback'leri
  `ServerPlayer.tick()` çağırır. `END_SERVER_TICK` hook'unda private listener ayrıca `doTick()` çağırır;
  ardından AI pipeline çalışır. Gerçek oyuncunun keep-alive ve movement anti-cheat'i çalıştırılmaz.
- `ServerPlayConnectionEvents.JOIN`, Fabric API source ve vanilla `placeNewPlayer` sırası incelendiğinde
  player-abilities paketi construction sırasında, global/level player registration'dan önce çalışır.
  Hook yalnızca joining player'a canlı companion PlayerInfo paketleri gönderir.
- `CompanionLifeCycle` ölüm anında public `MinecraftServer.getTickCount()` değerini kaydeder.
  `END_SERVER_TICK` hook'u `CompanionSpawner.serverTick` üzerinden her tick'te bir kez çağrı yapar;
  20 tam server tick sonra entity `removePlayerImmediately(..., DISCARDED)` ile silinir. Vanilla
  `LivingEntity.tickDeath()` bu `ServerPlayer` subclass'ında reliable bir hook değildir; explicit path kullanılır.
- Aynı cleanup path'i advancement listener'larını kapatır, `ClientboundPlayerInfoRemovePacket` gönderir
  ve manager kaydını identity-safe şekilde temizler; removed/disconnected companion'lar da temizlenir.
- `SERVER_STOPPING` hook'u dünyalar hâlâ varken aynı cleanup path'ini tüm companion'lara uygular;
  böylece integrated-server restart'ında registry'de companion kalmaz.
- Spawn sırasında private listener kurulduktan sonra vanilla'nın `initInventoryMenu()` çağrısı da
  container listener/synchronizer bağlantısını kurmak için uygulanır.
- Companion global `PlayerList`te olmadığı için vanilla'nın chunk-sender drain'i ona işlemez;
  listener tick'inde mevcut `ChunkTrackingView` içindeki pending chunk'lar `dropChunk` ile
  discard edilir. Client batch/ack sahtekarlığı veya reflection kullanılmaz.
- Bağımsız random UUID zorunludur. Kopyalanan signed texture'ların bu UUID ile klient tarafından
  kabul edileceği iddia edilmez; skin rendering in-game test gerektirir.
- Async skin lookup'ından sonra owner'ın hâlâ canlı olduğu ve ismin hâlâ serbest olduğu yeniden kontrol edilir.
- Follow yaw'ı vanilla `Entity.calculateViewVector` ile eşleşir: yatay forward `(-sin(yaw), cos(yaw))`,
  hedefe bakış `atan2(-dx, dz)`; pitch `-atan2(dy, horizontalDistance)`.
- `CompanionBlackboard` her companion için `knockbackVelocity` ve `knockbackTicks` tutar. `CompanionDamageController`
  entity kaynaklı ana hedef/sweep ve önceki i-frame'i sıfır olan başarılı ilk `ThrowableItemProjectile` isabetinde
  standart knockback uygular; delta movement'ı blackboard'a snapshot'lar. Aktif i-frame projectile spam'ı
  vanilla partial-hit veya custom hit/knockback efekti üretmez. Counter pozitifken `FollowModule` input yazmaz.
  `travel()` yalnızca AI input vektörünü sıfırlar ve vanilla `super.travel(Vec3.ZERO)` üzerinden friction,
  gravity, collision ve wall sliding'i çalıştırır; knockback delta'sını her tick yeniden uygulamaz.
  Non-projectile vanilla cooldown sayacı (`>10` eşiği) korunur; projectile real hit full-hit sayacı `20`'dir.
  Bu iki değer aynı davranış iddiası değildir. `hurtMarked` temizlendikten sonra `companionTick()`/`aiStep()`
  başında kayıtlı velocity yalnızca bir kez `setDeltaMovement` ile restore edilir.
- `CompanionFallController`, vanilla `travel()` sonrasında `doCheckFallDamage(dx, dy, dz, onGround())`
  çağırır; gerçek oyuncunun move packet handler'ındaki server-player fall path'ini taklit eder. Böylece
  `fallDistance` birikimi, block `fallOn()`/`causeFallDamage()` ve landing reset'i vanilla kurallarıyla
  çalışır. `ServerPlayer.checkFallDamage()` entity move sırasında boş kaldığı için aynı inişte ikinci
  automatic hasar çağrısı oluşmaz.
- Sprint interruption collision/hit yollarında korunur. Follow modülü yalnızca grounded, su içinde olmayan,
  destekli düz rota, target >4.0 blok ve collision yokken `setSprinting(true)` çağırır; aksi halde
  vanilla interruption'ı iptal etmez.
- `PreJumpController`, `HazardEvaluator` ve `LocalAStarPathfinder` hareketi `setPos()` ile teleport etmez;
  tüm hareket vanilla player tick/`travel()` collision ve wall-slide yolundan geçer. A* yalnız immutable
  block snapshot'ları üzerinde çalışır, node ve snapshot bütçeleri vardır; >3 blok düşüşler kabul edilmez.
- Companion su içindeyken `LocalAStarPathfinder.update()` çağrılmaz ve aktif yol iptal edilir. Takip
  mesafesi aşılmışsa hedefe doğrudan yüzmek için `zza=1.0F` ve `setJumping(true)` kullanılır; knockback
  önceliği ve follow-distance durdurma davranışı korunur.
- Equipment packet'ı companion'a ait private listener'a değil, aynı dimension ve 64 blok tracking range
  içindeki gerçek `ServerPlayer` viewer'lara gönderilir. Empty change map'i packet üretmez.
- `/companion followdistance` varsayılanı 1.8, `/companion followrange` varsayılanı 32.0'dır; her ikisi
  de maksimum 32.0'ı Brigadier ile sınırlar ve 3D mesafeyle çalışır. Hedefli formlar kayıtlı string
  argument ve canlı companion adı/seçici önerileri kullanır; unquoted selector'lar sibling literal
  dallarıyla parse edilir. `@a/@e` tüm izinli companion'ları, `@p/@n` en yakınını, `@r` rastgele birini,
  `@s` ilkini seçer; diğer girdi büyük/küçük harf duyarsız tam isimdir. Değiştirme işlemleri owner UUID'si
  veya `source.hasPermission(2)` kontrolünden geçer.
- `changeskin` yalnızca Mojang/online player textures property'sini kopyalar; kaynak skin'in model
  metadata'sı salt-okunur olarak tercihe çevrilir. `changemodel` texture JSON'unu decode/re-encode
  etmez; yalnız `aicompanion:slim` unsigned profil property'sini ve companion'ın `slimModel` alanını
  günceller. Existing PlayerInfo remove/update paketi bu property'yi client'a taşır; client mixin'i
  yalnız model alanını değiştirir. Her iki yol da companion'ın adını ve UUID'sini korur.
- FollowModule, owner UUID'sini `PlayerList.getPlayer(ownerUuid)` ile her tick yeniden çözümler;
  owner geri döndüğünde followTarget otomatik olarak yeniden bağlanır.
- Aktif `CompanionPathExecutor` rotası Pure Pursuit look-ahead ile node-atlamaz; yalnızca onaylanan yakın overshoot
  koşulunda `pathIndex` ilerler. Bitmiş rota `ownsRoute()` input kilidi oluşturmaz; yeni async rota gelene kadar
  flow fallback hareketi sürdürür ve yeniden istek proximity exit mesafesi `3.2` üzerinde yapılır. Async tamamlanan rota,
  executor eşikleri ve güvenli iptal kontrolü geçmeden yeni bir istek tarafından değiştirilemez;
  kabul edilmeyen tamamlanma bekletilir. Su, tırmanma, knockback ve air-lock dalları mevcut input
  önceliklerini korur; runtime/in-game doğrulaması ayrıdır.

## Doğrulama Durumu
- Graph-only route `2f76cc9`: Actions run `52243548646` / job `161558321208`, build pass (42s).
- Proximity exit synchronization `5bcf1a0`: Actions run `52243705007` / job `161558812322`, build pass (47s).
- Corrected node-overshoot revision `1538ba0`: Actions run `52244309232` / job `161560704613`, build pass (36s).
  The initial `f3cf965` run exposed only a floating-point boundary assertion in the new test; that test value was corrected.
- Node executor / goal-selection code revision `307c7ce`: Actions run `52237333291` / job `161538568756`,
  gerçek Gradle `build` ve JAR upload başarılı (`build pass`, 47s). In-game node traversal, water surfacing,
  parkour and long-range segment validation remain separate; no runtime completion is claimed from CI alone.
- Finished-route and corner-clearance correction `9c59a6e`: Actions run `52240177805` / job `161547606268`,
  `build pass` (41s), JAR upload successful. In-game Sphagetti corner traversal remains a separate validation item.
- Resmî 1.21.1 server JAR ve Mojang mappings SHA-1 değerleri doğrulandı; ilgili sınıfların bytecode'u incelendi.
- Düzeltilmiş mapping/remapper 6.148 sınıfı hatasız işledi. Önceki follow-up production kaynakları,
  ECJ 3.39.0/Java 21 ile named server + bundled libraries + compile-only Fabric/Mixin stubs kullanılarak
  exit 0 ve diagnostic olmadan derlendi. Bu gerçek Fabric/Gradle build veya runtime testi değildir.
- `src/test/java` unit testleri de derlendi; gerçek JUnit 4.13.2 runner ile **3 test geçti**.
  Kapsam: knockback counter/reset/default değerleri ve sprint'in strict >4.0, collision, safe-route,
  flat-route koşulları. Bu unit testler in-game GameTest'in yerini tutmaz.
- Loom 1.7 source'ü `useLegacyMixinAp = true` + `defaultRefmapName` gereksinimini doğruladı;
  `aicompanion.mixins.json` ve `fabric.mod.json` mixin config'i içerir.
- v0.2.1 follow-up 1. fazın tamamı Actions run `52187841081` / job `161380299792` ile `build pass` (39s)
  aldı; in-game selector/knockback/model/sprint doğrulaması bekleniyor.
- Güncel command/knockback revision `6312d42` Actions run `52203608715` / job `161430868392` ile
  `build pass` (31s) aldı; selector regression testleri geçti. In-game login/selector/knockback/i-frame/travel
  doğrulaması ve ayrı onaylı GameTest hâlâ bekleniyor.
- PR #4 HEAD `60a9b0f` için GitHub Actions run `52172236837` gerçek Gradle build ve JAR upload ile başarılıydı
  (48s). Artifact `aicompanion-mod`, ID `18001281273`, 58.937 bayttır. In-game ve GameTest doğrulaması bekleniyor.
- PR #5 code revision `24c4093` için Actions run `52176236328` / job `161342807027`: Gradle `build` ve JAR upload başarılı (`build pass`, 33s).
- Yerel gerekli komut `gradlew.bat build`; bu sandbox'ta wrapper/Gradle bulunmadığı için çalıştırılamadı.
  Gerçek server GameTest kurulumu kullanıcı tarafından ayrı onayda ertelendi; EULA veya ayrı gametest
  source set eklenmedi.
- Projectile Step 2 revision `89cf095`: Actions run `52212548130` / job `161459583227` ile gerçek
  Gradle `build` ve JAR upload başarılı (`build pass`, 42s); policy unit testleri build kapsamındaydı.
  In-game projectile spam/knockback ve ayrı onaylı GameTest hâlâ bekleniyor.
- Fall-damage correction `9e49f24`: Actions run `52212994790` / job `161460997985` ile gerçek Gradle
  `build` ve JAR upload başarılı (`build pass`, 35s). In-game fall-damage doğrulaması ve ayrı onaylı
  GameTest hâlâ bekleniyor; runtime tamamlama iddiası yapılmıyor.
- Step 4 code revision `62fde5e`: Actions run `52214172730` / job `161464794186` ile gerçek Gradle
  `build` ve JAR upload başarılı (`build pass`, 43s). In-game slim/wide, signed-texture ve client
  mixin application doğrulaması bekleniyor; runtime tamamlama iddiası yapılmıyor.
- Debug UI/3D revision `0400e87`: Actions run `52212160883` / job `161458352636` ile gerçek
  Gradle `build` ve JAR upload başarılı (`build pass`, 42s). In-game F9/drag/log/3D doğrulaması
  ve ayrı onaylı GameTest hâlâ bekleniyor; runtime tamamlama iddiası yapılmıyor.
- In-game kontrol listesi: mixin application/refmap, spawn sırasında null-channel/queue hatası,
  takip ve inventory tick'i, late join, ölüm/removal cleanup, copied skin rendering, knockback friction/
  gravity, sprint interruption/resume, equipment packets, water surfacing, pre-jump, hazard/drop avoidance
  ve async pathfinding.
