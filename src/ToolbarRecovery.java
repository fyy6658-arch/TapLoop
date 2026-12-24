package app.ying.taploop;

// The user's preference survives screen locks. Android's window attachment does not.
final class ToolbarRecovery {
    enum Action { REMOVE, HIDE, WAIT, CREATE, REBUILD, REVEAL, READY }
    static Action decide(boolean connected,boolean wanted,boolean unlocked,
                         boolean exists,boolean attached,boolean visible,boolean attaching){
        if(!connected || !wanted)return Action.REMOVE;
        if(!unlocked)return Action.HIDE;
        if(!exists)return Action.CREATE;
        if(!attached)return attaching?Action.WAIT:Action.REBUILD;
        return visible?Action.READY:Action.REVEAL;
    }
    static long delay(int attempt){
        return attempt<3?220:attempt<8?650:2500;
    }
}
