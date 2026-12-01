#ifndef LILITH_BRAIN_ABI_H
#define LILITH_BRAIN_ABI_H

#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

/**
 * Lilith-OS Brain <-> Harness C ABI Contract (v1)
 *
 * Designed for compiling your separate C++17/20 Brain repo directly into
 * Lilith-OS via NDK/CMake OR mirroring identical payloads over the Android
 * LocalSocket Unix Domain Socket ("lilith_brain_uds" / filesDir/lilith_brain.sock).
 */

typedef enum {
    LILITH_TASK_STARTED = 1,
    LILITH_TASK_HEARTBEAT = 2,
    LILITH_TASK_COMPLETED = 3,
    LILITH_TASK_FAILED = 4
} lilith_task_signal_t;

typedef struct {
    const char* models_dir;
    const char* rag_db_path;
    const char* gotcha_db_path;
    const char* soul_lmdb_path;
    const char* proot_root_dir;
    int32_t prefer_big_cores;
    int32_t thermal_throttled;
} lilith_brain_config_t;

typedef struct {
    void (*on_token_delta)(const char* utf8_chunk, void* user_data);
    void (*on_task_signal)(lilith_task_signal_t signal, const char* detail_json, void* user_data);
    /** Blind Keystore lookup: Harness returns decrypted secret via out_buf (caller wipes after use). */
    int32_t (*on_vault_request)(const char* alias, char* out_buf, size_t out_cap, void* user_data);
    /** ctx.tab dynamic UI schema emitted by Lua plugins. */
    void (*on_dynamic_tab_json)(const char* title, const char* schema_json, void* user_data);
    /** Shared Scratchpad blackboard sync. */
    void (*on_scratchpad_update)(const char* scratchpad_text, void* user_data);
    /** Universal Gotcha List entry emitted by Loop Breaker / Error Interceptor. */
    void (*on_gotcha_record)(const char* gotcha_json, void* user_data);
} lilith_harness_callbacks_t;

int32_t lilith_brain_init(const lilith_brain_config_t* config, const lilith_harness_callbacks_t* callbacks, void* user_data);
int32_t lilith_brain_submit_prompt(const char* request_json);
void lilith_brain_cancel(void);
void lilith_brain_set_soul_banter(int32_t enabled);
void lilith_brain_set_thermal_guard(int32_t throttled);
int64_t lilith_brain_heartbeat_ms(void);
void lilith_brain_shutdown(void);

#ifdef __cplusplus
}
#endif

#endif // LILITH_BRAIN_ABI_H
