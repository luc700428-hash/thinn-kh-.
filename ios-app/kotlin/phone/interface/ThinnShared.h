#import <Foundation/NSArray.h>
#import <Foundation/NSDictionary.h>
#import <Foundation/NSError.h>
#import <Foundation/NSObject.h>
#import <Foundation/NSSet.h>
#import <Foundation/NSString.h>
#import <Foundation/NSValue.h>

@class ThinnSharedPhone, UIViewController;

@protocol ThinnSharedSide;

NS_ASSUME_NONNULL_BEGIN
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wunknown-warning-option"
#pragma clang diagnostic ignored "-Wincompatible-property-type"
#pragma clang diagnostic ignored "-Wnullability"

#pragma push_macro("_Nullable_result")
#if !__has_feature(nullability_nullable_result)
#undef _Nullable_result
#define _Nullable_result _Nullable
#endif

__attribute__((swift_name("KotlinBase")))
@interface ThinnSharedBase : NSObject
- (instancetype)init __attribute__((unavailable));
+ (instancetype)new __attribute__((unavailable));
+ (void)initialize __attribute__((objc_requires_super));
@end

@interface ThinnSharedBase (ThinnSharedBaseCopying) <NSCopying>
@end

__attribute__((swift_name("KotlinMutableSet")))
@interface ThinnSharedMutableSet<ObjectType> : NSMutableSet<ObjectType>
@end

__attribute__((swift_name("KotlinMutableDictionary")))
@interface ThinnSharedMutableDictionary<KeyType, ObjectType> : NSMutableDictionary<KeyType, ObjectType>
@end

@interface NSError (NSErrorOutKotlinException)
@property (readonly) id _Nullable kotlinException;
@end

__attribute__((swift_name("KotlinNumber")))
@interface ThinnSharedNumber : NSNumber
- (instancetype)initWithChar:(char)value __attribute__((unavailable));
- (instancetype)initWithUnsignedChar:(unsigned char)value __attribute__((unavailable));
- (instancetype)initWithShort:(short)value __attribute__((unavailable));
- (instancetype)initWithUnsignedShort:(unsigned short)value __attribute__((unavailable));
- (instancetype)initWithInt:(int)value __attribute__((unavailable));
- (instancetype)initWithUnsignedInt:(unsigned int)value __attribute__((unavailable));
- (instancetype)initWithLong:(long)value __attribute__((unavailable));
- (instancetype)initWithUnsignedLong:(unsigned long)value __attribute__((unavailable));
- (instancetype)initWithLongLong:(long long)value __attribute__((unavailable));
- (instancetype)initWithUnsignedLongLong:(unsigned long long)value __attribute__((unavailable));
- (instancetype)initWithFloat:(float)value __attribute__((unavailable));
- (instancetype)initWithDouble:(double)value __attribute__((unavailable));
- (instancetype)initWithBool:(BOOL)value __attribute__((unavailable));
- (instancetype)initWithInteger:(NSInteger)value __attribute__((unavailable));
- (instancetype)initWithUnsignedInteger:(NSUInteger)value __attribute__((unavailable));
+ (instancetype)numberWithChar:(char)value __attribute__((unavailable));
+ (instancetype)numberWithUnsignedChar:(unsigned char)value __attribute__((unavailable));
+ (instancetype)numberWithShort:(short)value __attribute__((unavailable));
+ (instancetype)numberWithUnsignedShort:(unsigned short)value __attribute__((unavailable));
+ (instancetype)numberWithInt:(int)value __attribute__((unavailable));
+ (instancetype)numberWithUnsignedInt:(unsigned int)value __attribute__((unavailable));
+ (instancetype)numberWithLong:(long)value __attribute__((unavailable));
+ (instancetype)numberWithUnsignedLong:(unsigned long)value __attribute__((unavailable));
+ (instancetype)numberWithLongLong:(long long)value __attribute__((unavailable));
+ (instancetype)numberWithUnsignedLongLong:(unsigned long long)value __attribute__((unavailable));
+ (instancetype)numberWithFloat:(float)value __attribute__((unavailable));
+ (instancetype)numberWithDouble:(double)value __attribute__((unavailable));
+ (instancetype)numberWithBool:(BOOL)value __attribute__((unavailable));
+ (instancetype)numberWithInteger:(NSInteger)value __attribute__((unavailable));
+ (instancetype)numberWithUnsignedInteger:(NSUInteger)value __attribute__((unavailable));
@end

__attribute__((swift_name("KotlinByte")))
@interface ThinnSharedByte : ThinnSharedNumber
- (instancetype)initWithChar:(char)value;
+ (instancetype)numberWithChar:(char)value;
@end

__attribute__((swift_name("KotlinUByte")))
@interface ThinnSharedUByte : ThinnSharedNumber
- (instancetype)initWithUnsignedChar:(unsigned char)value;
+ (instancetype)numberWithUnsignedChar:(unsigned char)value;
@end

__attribute__((swift_name("KotlinShort")))
@interface ThinnSharedShort : ThinnSharedNumber
- (instancetype)initWithShort:(short)value;
+ (instancetype)numberWithShort:(short)value;
@end

__attribute__((swift_name("KotlinUShort")))
@interface ThinnSharedUShort : ThinnSharedNumber
- (instancetype)initWithUnsignedShort:(unsigned short)value;
+ (instancetype)numberWithUnsignedShort:(unsigned short)value;
@end

__attribute__((swift_name("KotlinInt")))
@interface ThinnSharedInt : ThinnSharedNumber
- (instancetype)initWithInt:(int)value;
+ (instancetype)numberWithInt:(int)value;
@end

__attribute__((swift_name("KotlinUInt")))
@interface ThinnSharedUInt : ThinnSharedNumber
- (instancetype)initWithUnsignedInt:(unsigned int)value;
+ (instancetype)numberWithUnsignedInt:(unsigned int)value;
@end

__attribute__((swift_name("KotlinLong")))
@interface ThinnSharedLong : ThinnSharedNumber
- (instancetype)initWithLongLong:(long long)value;
+ (instancetype)numberWithLongLong:(long long)value;
@end

__attribute__((swift_name("KotlinULong")))
@interface ThinnSharedULong : ThinnSharedNumber
- (instancetype)initWithUnsignedLongLong:(unsigned long long)value;
+ (instancetype)numberWithUnsignedLongLong:(unsigned long long)value;
@end

__attribute__((swift_name("KotlinFloat")))
@interface ThinnSharedFloat : ThinnSharedNumber
- (instancetype)initWithFloat:(float)value;
+ (instancetype)numberWithFloat:(float)value;
@end

__attribute__((swift_name("KotlinDouble")))
@interface ThinnSharedDouble : ThinnSharedNumber
- (instancetype)initWithDouble:(double)value;
+ (instancetype)numberWithDouble:(double)value;
@end

__attribute__((swift_name("KotlinBoolean")))
@interface ThinnSharedBoolean : ThinnSharedNumber
- (instancetype)initWithBool:(BOOL)value;
+ (instancetype)numberWithBool:(BOOL)value;
@end

__attribute__((objc_subclassing_restricted))
__attribute__((swift_name("Phone")))
@interface ThinnSharedPhone : ThinnSharedBase
+ (instancetype)alloc __attribute__((unavailable));
+ (instancetype)allocWithZone:(struct _NSZone *)zone __attribute__((unavailable));
+ (instancetype)phone __attribute__((swift_name("init()")));
@property (class, readonly, getter=shared) ThinnSharedPhone *shared __attribute__((swift_name("shared")));
- (void)awayLevel:(int32_t)level __attribute__((swift_name("away(level:)")));
- (void)beginSide:(id<ThinnSharedSide>)side group:(NSString * _Nullable)group __attribute__((swift_name("begin(side:group:)")));
- (void)catchUpSeconds:(double)seconds done:(void (^)(void))done __attribute__((swift_name("catchUp(seconds:done:)")));
- (double)nextWork __attribute__((swift_name("nextWork()")));
- (void)noticeId:(NSString *)id action:(NSString * _Nullable)action __attribute__((swift_name("notice(id:action:)")));
- (void)openedUrl:(NSString *)url __attribute__((swift_name("opened(url:)")));
- (UIViewController *)pageApart:(BOOL)apart __attribute__((swift_name("page(apart:)")));
- (void)prepareWidgetsDone:(void (^)(void))done __attribute__((swift_name("prepareWidgets(done:)")));
- (void)sayKind:(NSString *)kind done:(void (^)(NSString *))done __attribute__((swift_name("say(kind:done:)")));
- (void)showPage:(NSString *)page __attribute__((swift_name("show(page:)")));
- (void)topPoints:(double)points __attribute__((swift_name("top(points:)")));
- (void)widgetTappedKey:(NSString *)key __attribute__((swift_name("widgetTapped(key:)")));
- (void)widgetsChanged __attribute__((swift_name("widgetsChanged()")));
@end

__attribute__((swift_name("Side")))
@protocol ThinnSharedSide
@required
- (BOOL)alarmId:(NSString *)id at:(double)at title:(NSString *)title sound:(NSString *)sound days:(NSString *)days __attribute__((swift_name("alarm(id:at:title:sound:days:)")));
- (void)barsDarkText:(BOOL)darkText hidden:(BOOL)hidden __attribute__((swift_name("bars(darkText:hidden:)")));
- (NSString *)drawNotes __attribute__((swift_name("drawNotes()")));
- (void)hurry __attribute__((swift_name("hurry()")));
- (void)dropAlarmId:(NSString *)id __attribute__((swift_name("dropAlarm(id:)")));
- (void)liveId:(NSString *)id kind:(NSString *)kind title:(NSString *)title text:(NSString *)text brief:(NSString *)brief part:(double)part until:(double)until ends:(double)ends weight:(double)weight color:(int32_t)color buttons:(NSString *)buttons on:(BOOL)on __attribute__((swift_name("live(id:kind:title:text:brief:part:until:ends:weight:color:buttons:on:)")));
- (BOOL)liveAllowed __attribute__((swift_name("liveAllowed()")));
- (NSString *)mainStack __attribute__((swift_name("mainStack()")));
- (int32_t)oggChannelsH:(int64_t)h __attribute__((swift_name("oggChannels(h:)")));
- (void)oggCloseH:(int64_t)h __attribute__((swift_name("oggClose(h:)")));
- (int32_t)oggFramesH:(int64_t)h __attribute__((swift_name("oggFrames(h:)")));
- (int64_t)oggOpenPath:(NSString *)path __attribute__((swift_name("oggOpen(path:)")));
- (int32_t)oggRateH:(int64_t)h __attribute__((swift_name("oggRate(h:)")));
- (int32_t)oggReadH:(int64_t)h address:(int64_t)address frames:(int32_t)frames __attribute__((swift_name("oggRead(h:address:frames:)")));
- (void)oggRewindH:(int64_t)h __attribute__((swift_name("oggRewind(h:)")));
- (void)reloadWidgets __attribute__((swift_name("reloadWidgets()")));
@end

#pragma pop_macro("_Nullable_result")
#pragma clang diagnostic pop
NS_ASSUME_NONNULL_END
