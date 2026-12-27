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
│   └── CompanionPersistentState.java # companion-only stats/advancements
├── spawn
│   └── CompanionSpawner.java    # async skin, no-socket listener, spawn ve yaşam döngüsü
├── navigation
│   └── FollowModule.java        # pasif takip (vanilla player tick/travel)
├── command
│   └── CompanionCommand.java    # /companion spawn <isim>
└── mixin
    └── PlayerListMixin.java     # global PlayerList stats/advancement kayıtlarını atlar
```

## Sınıf Sorumlulukları (1 satır)
- **AiCompanionMod** — komutu, gerçek oyuncunun JOIN profil senkronizasyonunu ve tick hook'larını kaydeder.
- **CompanionModule** — `tick(blackboard, player)` sözleşmesi; her modül tek yetenek.
- **CompanionBlackboard** — Modüller arası paylaşılan durum (busyWithCombat, state, target, followRange…).
- **CompanionManager** — Companion'ları isim/UUID ile tutar ve AI pipeline'ını çalıştırır.
- **CompanionPlayer** — `ServerPlayer` alt sınıfı; her AI tick'inde modülleri sırayla çağırır.
- **CompanionPersistentState** — Companion için kalıcı dosya yazmayan stats/advancement nesneleri üretir.
- **PlayerListMixin** — Yalnızca `CompanionPlayer` için global stats/advancement map kayıtlarını atlar; gerçek oyuncularda vanilla davranışı değişmez.
- **CompanionSpawner** — Mojang'dan async skin çeker; private no-socket connection, spawn paketi, blok çarpışması ve cleanup yönetir.
- **FollowModule** — Hedef oyuncuyu vanilla player tick/`travel()` ile takip eder.
- **CompanionCommand** — `/companion spawn <isim>` komutu (async skin entegrasyonu).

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
- `END_SERVER_TICK` lifecycle hook'u ölü, removed veya disconnected companion'ları
  `removePlayerImmediately(..., DISCARDED)` ile siler, advancement listener'larını kapatır,
  `ClientboundPlayerInfoRemovePacket` gönderir ve manager kaydını identity-safe şekilde temizler.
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

## Doğrulama Durumu
- Resmî 1.21.1 server JAR ve Mojang mappings SHA-1 değerleri doğrulandı; ilgili sınıfların bytecode'u incelendi.
- Düzeltilmiş mapping/remapper 6.148 sınıfı hatasız işledi. ECJ 3.45.0/Java 21 kaynak kontrolü,
  tüm mod kaynakları + compile-only Fabric/Mixin stubs ile exit 0 ve **zero warnings** verdi
  (`.cache/arena-tools/ecj-latest.log`). Bu gerçek Fabric/Gradle build veya runtime testi değildir.
- Loom 1.7 source'ü `useLegacyMixinAp = true` + `defaultRefmapName` gereksinimini doğruladı;
  `aicompanion.mixins.json` ve `fabric.mod.json` mixin config'i içerir.
- Gerçek Fabric API binary indirme GitHub asset redirect'inde TLS EOF verdi; Gradle wrapper/dependency cache
  ve tam JDK compiler mevcut değil. Full Gradle build, mod JAR ve in-game test henüz çalıştırılmadı.
- In-game kontrol listesi: mixin application/refmap, spawn sırasında null-channel/queue hatası,
  takip ve inventory tick'i, late join, ölüm/removal cleanup ve copied skin rendering.
