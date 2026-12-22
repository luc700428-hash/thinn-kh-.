package io.atmos.weather.task

import io.atmos.weather.ui.iosAppearNext
import io.atmos.weather.ui.appleBouncingScroll

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.WorkspacePageDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import io.atmos.weather.ui.*
import java.time.LocalDate
import java.time.LocalDateTime

/** Real offline CRUD for personal items, with editable dates/times and optional inexact notification. */
@Composable
fun TaskCenterPage(onClose:()->Unit) {
    val context=LocalContext.current
    var tasks by remember {mutableStateOf(TaskStore.load(context))}
    var editing by remember {mutableStateOf<ThinnTask?>(null)}
    var editingOpen by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    fun persist(next:List<ThinnTask>) {
        runCatching{TaskStore.save(context,next)}
            .onSuccess{tasks=next;error=""}
            .onFailure{error="儲存失敗，請確認裝置空間是否足夠"}
    }
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        AppSystemBars(MaterialTheme.colorScheme.background.red<.5f)
        // The same page frame as 地震報告: a fixed centred title with the round back control, then the content.
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth()) {
                io.atmos.weather.ui.IOSSettingsHeader("我的事項",onClose)
                GlassIconButton(onClick={editing=null;editingOpen=true},modifier=Modifier.align(Alignment.CenterEnd).padding(end=16.dp)) {
                    Icon(Icons.Rounded.Add,io.atmos.weather.ui.trd("新增事項"),tint=ThinnDesignTokens.accent)
                }
            }
        Column(Modifier.weight(1f)
            .appleBouncingScroll().verticalScroll(rememberScrollState())
            .padding(horizontal=16.dp).padding(top=6.dp,bottom=32.dp).widthIn(max=640.dp).align(Alignment.CenterHorizontally),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(error.isNotBlank())Text(error,color=ThinnDesignTokens.critical)
            val now=System.currentTimeMillis()
            val today=LocalDate.now()
            fun dayOf(t:ThinnTask)=LocalDate.of(t.year,t.month,t.day)
            val open=tasks.filter{!it.completed}.sortedBy{it.dueMillis()}
            val overdue=open.filter{it.dueMillis()<now}
            val todays=open.filter{it.dueMillis()>=now&&dayOf(it)==today}
            val tomorrow=open.filter{dayOf(it)==today.plusDays(1)}
            val later=open.filter{dayOf(it)>today.plusDays(1)}
            val done=tasks.filter{it.completed}.sortedByDescending{it.dueMillis()}
            // Four tiles, like smart lists: what is late, today, everything open, done.
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                TaskTile("今天",todays.size,Icons.Rounded.Today,Color(0xFF0A84FF),Modifier.weight(1f))
                TaskTile("逾期",overdue.size,Icons.Rounded.Schedule,Color(0xFFFF453A),Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                TaskTile("全部待辦",open.size,Icons.Rounded.Inbox,Color(0xFF636366),Modifier.weight(1f))
                TaskTile("已完成",done.size,Icons.Rounded.CheckCircle,Color(0xFF30D158),Modifier.weight(1f))
            }
            if(tasks.isEmpty()) {
                Column(Modifier.fillMaxWidth().iosAppearNext().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).padding(22.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xFF5AC8FA),Color(0xFF0A84FF)))),
                        contentAlignment=Alignment.Center){Icon(Icons.Rounded.Checklist,null,tint=Color.White,modifier=Modifier.size(34.dp))}
                    Spacer(Modifier.height(12.dp))
                    Text("清單是空的",fontSize=20.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                    Text("記下要做的事，設好日期和時間，到時會提醒你。",fontSize=15.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    GlassButton(onClick={editing=null;editingOpen=true},modifier=Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Add,null,tint=MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(6.dp));Text("新增事項",color=MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
            fun toggle(task:ThinnTask,checked:Boolean)=persist(tasks.map{if(it.id==task.id)it.copy(completed=checked)else it})
            listOf(Triple("逾期",Color(0xFFFF453A),overdue),Triple("今天",Color(0xFF0A84FF),todays),
                Triple("明天",Color(0xFFFF9F0A),tomorrow),Triple("之後",Color(0xFF8E8E93),later)).forEach{(title,tint,items)->
                if(items.isNotEmpty()) TaskGroup(title,tint,items,now,{editing=it;editingOpen=true},::toggle)
            }
            var showDone by remember{mutableStateOf(false)}
            if(done.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable{showDone=!showDone}.padding(horizontal=6.dp,vertical=8.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text("已完成 ${done.size}",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=16.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                    Text(if(showDone)"隱藏" else "顯示",color=ThinnDesignTokens.accent,fontSize=15.sp)
                }
                androidx.compose.animation.AnimatedVisibility(showDone) {
                    TaskGroup(null,Color(0xFF30D158),done,now,{editing=it;editingOpen=true},::toggle)
                }
            }
            Text("清單只保存在這支手機。",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(start=4.dp))
        }
        }
    }
    if(editingOpen) TaskEditor(existing=editing,persistenceError=error,onDismiss={editingOpen=false},
        onSave={item->
            val updated=if(editing==null) tasks+item else tasks.map{if(it.id==editing?.id)item else it}
            persist(updated)
            if(error.isEmpty())editingOpen=false
        },onDelete=if(editing==null)null else {{
            persist(tasks.filterNot{it.id==editing?.id})
            if(error.isEmpty())editingOpen=false
        }})
}

@Composable
private fun TaskEditor(existing:ThinnTask?,persistenceError:String,onDismiss:()->Unit,onSave:(ThinnTask)->Unit,onDelete:(()->Unit)?) {
 val today=remember{LocalDateTime.now().plusHours(1)}
 var name by remember(existing?.id){mutableStateOf(existing?.title?:"")};var note by remember(existing?.id){mutableStateOf(existing?.note?:"")}
 var date by remember(existing?.id){mutableStateOf(existing?.let{LocalDate.of(it.year,it.month,it.day)}?:today.toLocalDate())}
 var hour by remember(existing?.id){mutableIntStateOf(existing?.hour?:today.hour)};var minute by remember(existing?.id){mutableIntStateOf(existing?.minute?:today.minute)}
 var alert by remember(existing?.id){mutableStateOf(existing?.notify?:true)};var error by remember{mutableStateOf("")}
 var dateOpen by remember{mutableStateOf(false)};var timeOpen by remember{mutableStateOf(false)};var pending by remember{mutableStateOf<ThinnTask?>(null)}
 io.atmos.weather.ui.IOSFormSheet(if(existing==null)"新增事項" else "編輯事項",onDismiss=onDismiss,validate={
  error=if(name.isBlank())"請輸入事項名稱" else ""
  if(error.isBlank())pending=ThinnTask(id=existing?.id?:java.util.UUID.randomUUID().toString(),title=name.trim(),note=note.trim(),year=date.year,month=date.monthValue,day=date.dayOfMonth,hour=hour,minute=minute,completed=existing?.completed?:false,notify=alert)
  error.isBlank()
 },onDone={pending?.let(onSave)}){
  Text("事項名稱",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
  GlassOutlinedTextField(name,{name=it.take(100)},label={Text("例如：帶雨傘、領包裹",color=MaterialTheme.colorScheme.onSurfaceVariant)})
  Text("備註（選填）",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
  GlassOutlinedTextField(note,{note=it.take(500)},singleLine=false,label={Text("簡單記下重要資訊",color=MaterialTheme.colorScheme.onSurfaceVariant)})
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)){
   TaskEditorRow("日期","${date.year}年${date.monthValue}月${date.dayOfMonth}日"){dateOpen=true}
   Box(Modifier.padding(start=16.dp).fillMaxWidth().height(.5.dp).background(MaterialTheme.colorScheme.outline))
   TaskEditorRow("時間",(if(hour<12)"上午 " else "下午 ")+"%d:%02d".format(if(hour%12==0)12 else hour%12,minute)){timeOpen=true}
   Box(Modifier.padding(start=16.dp).fillMaxWidth().height(.5.dp).background(MaterialTheme.colorScheme.outline))
   Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text("提醒我",color=MaterialTheme.colorScheme.onSurface,fontSize=17.sp,modifier=Modifier.weight(1f));GlassSwitch(alert,{alert=it})}
  }
  Text("背景提醒可能因手機省電設定延遲。",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
  val displayedError=error.ifBlank{persistenceError}
  if(displayedError.isNotBlank())Text(displayedError,color=ThinnDesignTokens.critical,fontSize=14.sp)
  onDelete?.let{delete->GlassOutlinedButton(onClick=io.atmos.weather.haptics.snapped(delete),modifier=Modifier.fillMaxWidth()){Text("刪除事項",color=ThinnDesignTokens.critical)}}
 }
 if(dateOpen){var draft by remember{mutableStateOf(date)};io.atmos.weather.ui.IOSFormSheet("選擇日期",onDismiss={dateOpen=false},onDone={date=draft;dateOpen=false}){io.atmos.weather.ui.IOSDateDrums(draft,{draft=it})}}
 if(timeOpen){var h by remember{mutableIntStateOf(hour)};var m by remember{mutableIntStateOf(minute)};io.atmos.weather.ui.IOSFormSheet("選擇時間",onDismiss={timeOpen=false},onDone={hour=h;minute=m;timeOpen=false}){io.atmos.weather.ui.IOSClockDrums(h,m,{h=it},{m=it})}}
}
@Composable private fun TaskEditorRow(label:String,value:String,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clickable(onClick=onClick).padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,color=MaterialTheme.colorScheme.onSurface,fontSize=17.sp,modifier=Modifier.weight(1f));Text(value,color=MaterialTheme.colorScheme.primary,fontSize=16.sp);Spacer(Modifier.width(9.dp));io.atmos.weather.ui.SettingsChevron()}
}


@Composable private fun TaskTile(label:String,count:Int,icon:androidx.compose.ui.graphics.vector.ImageVector,tint:Color,modifier:Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface).padding(14.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(99.dp)).background(tint),contentAlignment=Alignment.Center){Icon(icon,null,tint=Color.White,modifier=Modifier.size(19.dp))}
            Spacer(Modifier.weight(1f))
            Text("$count",color=MaterialTheme.colorScheme.onSurface,fontSize=26.sp,fontWeight=FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text(label,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
    }
}

/** A titled group of items: round check, title (struck through when done), time and bell. */
@Composable private fun TaskGroup(title:String?,tint:Color,items:List<ThinnTask>,now:Long,onOpen:(ThinnTask)->Unit,onCheck:(ThinnTask,Boolean)->Unit) {
    val p=MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        if(title!=null) Text(title,color=tint,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=4.dp,bottom=6.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surface)) {
            items.forEachIndexed{i,task->
                if(i>0)Box(Modifier.padding(start=52.dp).fillMaxWidth().height(.5.dp).background(p.onSurface.copy(alpha=.1f)))
                Row(Modifier.fillMaxWidth().clickable(onClickLabel="編輯 ${task.title}"){onOpen(task)}.padding(horizontal=14.dp,vertical=12.dp),
                    verticalAlignment=Alignment.Top) {
                    val fill by androidx.compose.animation.core.animateFloatAsState(if(task.completed)1f else 0f,androidx.compose.animation.core.spring(.6f,500f),label="check")
                    Box(Modifier.padding(top=1.dp).size(24.dp).clip(RoundedCornerShape(99.dp))
                        .border(2.dp,if(task.completed)tint else p.onSurfaceVariant.copy(alpha=.5f),RoundedCornerShape(99.dp))
                        .clickable(onClickLabel=if(task.completed)"標為未完成" else "標為完成"){onCheck(task,!task.completed)},contentAlignment=Alignment.Center) {
                        Box(Modifier.size(16.dp*fill).clip(RoundedCornerShape(99.dp)).background(tint))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(task.title,color=if(task.completed)p.onSurfaceVariant else p.onSurface,fontSize=17.sp,
                            textDecoration=if(task.completed)androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                        if(task.note.isNotBlank())Text(task.note,color=p.onSurfaceVariant,fontSize=14.sp,maxLines=2)
                        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(top=2.dp)) {
                            val late=!task.completed&&task.dueMillis()<now
                            Text("%d/%d %02d:%02d".format(task.month,task.day,task.hour,task.minute),color=if(late)Color(0xFFFF453A) else p.onSurfaceVariant,fontSize=14.sp)
                            if(task.notify&&!task.completed){Spacer(Modifier.width(6.dp));Icon(Icons.Rounded.NotificationsActive,io.atmos.weather.ui.trd("會提醒"),tint=p.onSurfaceVariant,modifier=Modifier.size(15.dp))}
                        }
                    }
                }
            }
        }
    }
}
