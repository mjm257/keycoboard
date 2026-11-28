#include <jni.h>
#include <string>
#include "rime_api.h"

namespace {
RimeApi* api = rime_get_api();
RimeSessionId session = 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_suiyan_keyboard_PinyinEngine_nativeStart(JNIEnv* env, jclass, jstring shared, jstring user) {
    if (session) return JNI_TRUE;
    const char* shared_path = env->GetStringUTFChars(shared, nullptr);
    const char* user_path = env->GetStringUTFChars(user, nullptr);
    RIME_STRUCT(RimeTraits, traits);
    traits.shared_data_dir = shared_path;
    traits.user_data_dir = user_path;
    traits.distribution_name = "Suiyan";
    traits.distribution_code_name = "suiyan";
    traits.distribution_version = "1";
    traits.app_name = "rime.suiyan";
    traits.min_log_level = 2;
    traits.log_dir = "";
    api->setup(&traits);
    api->initialize(&traits);
    if (api->start_maintenance(false)) api->join_maintenance_thread();
    session = api->create_session();
    env->ReleaseStringUTFChars(user, user_path);
    env->ReleaseStringUTFChars(shared, shared_path);
    return session != 0;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_dev_suiyan_keyboard_PinyinEngine_nativeCandidates(JNIEnv* env, jclass, jstring schema, jstring input) {
    std::string result;
    if (session) {
        const char* schema_id = env->GetStringUTFChars(schema, nullptr);
        const char* code = env->GetStringUTFChars(input, nullptr);
        api->clear_composition(session);
        if (api->select_schema(session, schema_id)) {
            for (auto cursor = code; *cursor; ++cursor) api->process_key(session, *cursor, 0);
            RimeCandidateListIterator iterator{};
            if (api->candidate_list_begin(session, &iterator)) {
                for (int i = 0; i < 24 && api->candidate_list_next(&iterator); ++i) {
                    if (iterator.candidate.text) {
                        result += iterator.candidate.text;
                        result += '\n';
                    }
                }
                api->candidate_list_end(&iterator);
            }
        }
        env->ReleaseStringUTFChars(input, code);
        env->ReleaseStringUTFChars(schema, schema_id);
    }
    auto output = env->NewByteArray(static_cast<jsize>(result.size()));
    if (output && !result.empty()) env->SetByteArrayRegion(output, 0, result.size(), reinterpret_cast<const jbyte*>(result.data()));
    return output;
}
