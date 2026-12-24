# Hello World Tutorial for NIBs

This tutorial shows how to write a Cocoa application in Java without AWT, with the user interface loaded from a NIB
file. It uses the mappings of `rococoa-appkit`.

## Main class

```java
import org.rococoa.cocoa.appkit.NSApplication;
import org.rococoa.cocoa.foundation.NSAutoreleasePool;

public class Main {
    public static void main(String[] args) {
        final NSAutoreleasePool pool = NSAutoreleasePool.new_();
        try {
            // Connects to the window server. Call before using any other class of AppKit
            final NSApplication app = NSApplication.sharedApplication();
            final WindowController controller = new WindowController();
            // Runs the main event loop until the application is terminated
            app.run();
        }
        finally {
            pool.drain();
        }
    }
}
```

## Run on the main thread

AppKit must be used on the main thread of the process. By default, the `java` launcher runs `main` on another thread, and
creating a window fails with `NSWindow should only be instantiated on the main thread!`. Run with the option

```
-XstartOnFirstThread
```

Do not use AWT, Swing or JavaFX in the same process, as these run their own event loop on the main thread.

## Design the NIB file

Interface Builder in Xcode only connects outlets and actions it knows from a class. Add a header file for the controller
to your Xcode project. It is only used at design time and requires no implementation.

```objc
#import <Cocoa/Cocoa.h>

@interface WindowController : NSObject
@property (assign) IBOutlet NSWindow *mainWindow;
- (IBAction)buttonClicked:(id)sender;
@end
```

Create a file `MyNib.xib` with a window and add a button.

1. Set the class of _File's Owner_ to `WindowController`.
2. Connect the outlet `mainWindow` of _File's Owner_ to the window.
3. Connect the button to the action `buttonClicked:` of _File's Owner_.

Compile it with

```bash
ibtool --compile MyNib.nib MyNib.xib
```

and copy `MyNib.nib` to `Contents/Resources` of your application bundle.

## Implement the controller

The controller is the owner of the NIB file. Outlets are set by calling the setter, and actions call the method with the
name of the action.

```java
import org.rococoa.ID;
import org.rococoa.ObjCObjectByReference;
import org.rococoa.Rococoa;
import org.rococoa.cocoa.appkit.NSBundleNibLoading;
import org.rococoa.cocoa.appkit.NSWindow;
import org.rococoa.cocoa.foundation.NSArray;
import org.rococoa.cocoa.foundation.NSBundle;
import org.rococoa.cocoa.foundation.NSObject;

public class WindowController {

    /**
     * Objective-C object forwarding messages to this instance. Released when garbage collected, therefore keep a
     * reference for as long as it is used from Objective-C.
     */
    private final NSObject proxy = Rococoa.proxy(this, NSObject.class);

    /**
     * Keep a reference to the objects in the NIB
     */
    private final NSArray topLevelObjects;

    private NSWindow window;

    public WindowController() {
        final ObjCObjectByReference objects = new ObjCObjectByReference();
        // Methods added to NSBundle by AppKit
        final NSBundleNibLoading bundle = Rococoa.cast(NSBundle.mainBundle(), NSBundleNibLoading.class);
        if (!bundle.loadNibNamed_owner_topLevelObjects("MyNib", proxy.id(), objects)) {
            throw new IllegalStateException("Couldn't load MyNib.nib");
        }
        topLevelObjects = objects.getValueAs(NSArray.class);
    }

    // Outlet mainWindow
    public void setMainWindow(NSWindow window) {
        this.window = window;
        System.out.println("Outlet set to: " + window.title());
    }

    // Action buttonClicked:
    public void buttonClicked(ID sender) {
        System.out.println("Hello World from: " + sender);
    }
}
```

When not running from an application bundle, replace `NSBundle.mainBundle()` with `NSBundle.bundleWithPath(path)` for the
directory containing the NIB file.

## Implement a delegate

Add the methods of the delegate you need to the controller

```java
public void windowWillClose(NSNotification notification) {
    System.out.println("Window will close");
}
```

and set it with

```java
window.setDelegate(proxy.id());
```

The delegate is not retained by the window. See
[Memory Management](Memory.md#java-weak-references-and-rococoa-proxies).
