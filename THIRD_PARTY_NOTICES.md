# Third-party notices

## ExteraGram plugin architecture and SDK

Repository: https://github.com/exteraSquad/exteraGram  
Reference revision used for the Opexless porting study: b4d852f48f2734a0bee1a74a0939be621612262a.

The ExteraGram source tree identifies the covered plugin material as licensed under GNU GPL version 3 or later, with additional terms in ADDITIONAL_TERMS.md. The covered material includes code under com.exteragram.messenger, plugins-pysdk, and the ExteraGram-authored changes to other files. The additional terms require preservation of source-file author/copyright notices and a visible statement with a link to ExteraGram in the UI/legal-notice area of modified applications that use covered material. Modified versions must not be presented as the original ExteraGram or endorsed by its authors.

The complete license text and additional terms are stored alongside this notice:
- licenses/exteragram/LICENSE-GPL-3.0.txt
- licenses/exteragram/ADDITIONAL_TERMS.md

This notice applies only to ExteraGram-derived material actually copied or adapted into Opexless. It does not re-license Telegram source code or unrelated third-party libraries. Each dependency retains its own license and notices.


## exteraHook

Repository: https://github.com/exteraSquad/exteraHook  
Reference revision: current upstream source read during the dependency spike on 2026-12-17.

exteraHook is a Java method-hooking library with an Xposed-compatible API. Its source is licensed under GNU LGPL version 3 or later, with additional terms in ADDITIONAL_TERMS.md. Those terms require applications with a user interface that ship exteraHook to identify the library, with a link to its repository, in the legal notices they display. The source-file copyright headers must be preserved where source is adapted.

The complete license and additional terms are stored here:
- licenses/exterahook/COPYING.LESSER
- licenses/exterahook/ADDITIONAL_TERMS.md
- licenses/exterahook/NOTICE.md

Third-party components used by exteraHook (including LSPlant, ShadowHook and Xposed compatibility material) retain their own licenses. See NOTICE.md and the upstream repository for the exact component notices.
