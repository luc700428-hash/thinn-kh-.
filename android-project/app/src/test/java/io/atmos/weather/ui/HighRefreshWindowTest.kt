package io.atmos.weather.ui

import android.app.Activity
import android.app.Application
import android.os.Build
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[31,35],application=Application::class)
class HighRefreshWindowTest {
    @Test fun appliesTheTopWindowModeAndItsRateToExistingChildren() {
        val controller=Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val activity=controller.get();val root=FrameLayout(activity);val nested=FrameLayout(activity);val child=TextView(activity)
            HighRefreshWindow.setHighRefresh(activity,true)
            root.addView(nested);nested.addView(child);activity.setContentView(root)
            val original=activity.window.decorView.display!!.mode
            HighRefreshWindow.apply(activity.window,root)
            assertTrue(activity.window.attributes.preferredRefreshRate>0f)
            assertEquals(original.physicalWidth,activity.window.decorView.display!!.mode.physicalWidth)
            assertEquals(original.physicalHeight,activity.window.decorView.display!!.mode.physicalHeight)
            val top=activity.window.attributes.preferredRefreshRate
            if(Build.VERSION.SDK_INT>=35) {
                assertEquals(top,root.requestedFrameRate,0f);assertEquals(top,nested.requestedFrameRate,0f);assertEquals(top,child.requestedFrameRate,0f)
            }
            val rate=activity.window.attributes.preferredRefreshRate;val id=activity.window.attributes.preferredDisplayModeId
            HighRefreshWindow.apply(activity.window,root)
            assertEquals(rate,activity.window.attributes.preferredRefreshRate,0f);assertEquals(id,activity.window.attributes.preferredDisplayModeId)
            val later=TextView(activity);nested.addView(later)
            HighRefreshWindow.apply(activity.window,root)
            if(Build.VERSION.SDK_INT>=35)assertEquals(top,later.requestedFrameRate,0f)
        } finally{controller.pause().stop().destroy()}
    }

    /** 26.1.016: a map or a world in 3D joins a page long after its window has asked. */
    @Test fun aViewThatJoinsLaterAsksForTheSameRate() {
        val controller=Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val activity=controller.get();val root=FrameLayout(activity);activity.setContentView(root)
            HighRefreshWindow.setHighRefresh(activity,true);HighRefreshWindow.apply(activity.window,root)
            val later=TextView(activity);root.addView(later);HighRefreshWindow.joined(root)
            if(Build.VERSION.SDK_INT>=35)assertEquals(root.requestedFrameRate,later.requestedFrameRate,0f)
        } finally{controller.pause().stop().destroy()}
    }

    @Test fun switchedOffTheSystemChoosesTheRefreshRate() {
        val controller=Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val activity=controller.get();val root=FrameLayout(activity);val child=TextView(activity)
            root.addView(child);activity.setContentView(root)
            HighRefreshWindow.setHighRefresh(activity,true);HighRefreshWindow.apply(activity.window,root)
            HighRefreshWindow.setHighRefresh(activity,false);HighRefreshWindow.apply(activity.window,root)
            assertEquals(0f,activity.window.attributes.preferredRefreshRate,0f)
            assertEquals(0,activity.window.attributes.preferredDisplayModeId)
            if(Build.VERSION.SDK_INT>=35)assertTrue(child.requestedFrameRate.isNaN()||child.requestedFrameRate<=0f)
        } finally{controller.pause().stop().destroy()}
    }

    @Test fun weatherMotionRaisesTheRateOnlyWhileItPlays() {
        val controller=Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val activity=controller.get();val root=FrameLayout(activity);val child=TextView(activity)
            root.addView(child);activity.setContentView(root)
            HighRefreshWindow.setHighRefresh(activity,false);HighRefreshWindow.apply(activity.window,root)
            HighRefreshWindow.motion(root,true)
            // The vote is always given back, so a failure here never leaves the rate raised for the other tests.
            try {
                assertTrue(activity.window.attributes.preferredRefreshRate>0f)
                if(Build.VERSION.SDK_INT>=35)assertEquals(activity.window.attributes.preferredRefreshRate,child.requestedFrameRate,0f)
            } finally { HighRefreshWindow.motion(root,false) }
            assertEquals(0f,activity.window.attributes.preferredRefreshRate,0f)
            assertEquals(0,activity.window.attributes.preferredDisplayModeId)
        } finally{controller.pause().stop().destroy()}
    }
}
