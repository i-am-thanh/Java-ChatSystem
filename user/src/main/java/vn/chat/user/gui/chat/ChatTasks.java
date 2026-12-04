package vn.chat.user.gui.chat;

import javax.swing.SwingWorker;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Captures inputs on EDT; performs I/O in background; publishes only on EDT. */
public final class ChatTasks {
    private ChatTasks(){}
    public static <T> SwingWorker<T,Void> run(Callable<T> work,Consumer<T> success,Consumer<Throwable> failure){
        SwingWorker<T,Void> worker=new SwingWorker<>(){
            protected T doInBackground()throws Exception{return work.call();}
            protected void done(){try{success.accept(get());}catch(CancellationException ignored){}catch(Exception e){Throwable cause=e instanceof ExecutionException?e.getCause():e;failure.accept(cause);}}
        };worker.execute();return worker;
    }
    public static String message(Throwable error){return error.getMessage()==null?"Không kết nối được server.":error.getMessage();}
}
