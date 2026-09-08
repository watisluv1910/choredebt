package tk.vhhg.choredebt.service

import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupCodeChangedPort
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.GroupDebtsChangedPort

/**
 * Coordinates all [GroupDebtsChangedPort] beans by forwarding each notification.
 *
 * Injected as `@Primary`. Skips this composite itself so fan-out cannot recurse.
 * Delegates are invoked in Spring's ordered stream.
 *
 */
@Component
@Primary
class CompositeGroupDebtsChangedPort(
    private val delegates: ObjectProvider<GroupDebtsChangedPort>,
) : GroupDebtsChangedPort {
    /**
     * Forward a debt-change notification to every other [GroupDebtsChangedPort] bean.
     *
     * @param groupId group whose debt views should refresh.
     */
    override fun onGroupDebtsChanged(groupId: GroupId) {
        delegates.orderedStream().filter { it !== this }.forEach { it.onGroupDebtsChanged(groupId) }
    }
}

/**
 * Coordinates all [GroupChoresChangedPort] beans by forwarding each notification.
 *
 * Injected as `@Primary`. Skips this composite itself so fan-out cannot recurse.
 * Delegates are invoked in Spring's ordered stream.
 *
 */
@Component
@Primary
class CompositeGroupChoresChangedPort(
    private val delegates: ObjectProvider<GroupChoresChangedPort>,
) : GroupChoresChangedPort {
    /**
     * Forward a chore-change notification to every other [GroupChoresChangedPort] bean.
     *
     * @param groupId group whose chore views should refresh.
     */
    override fun onGroupChoresChanged(groupId: GroupId) {
        delegates.orderedStream().filter { it !== this }.forEach { it.onGroupChoresChanged(groupId) }
    }
}

/**
 * Coordinates all [GroupCodeChangedPort] beans by forwarding each notification.
 *
 * Injected as `@Primary`. Skips this composite itself so fan-out cannot recurse.
 * Delegates are invoked in Spring's ordered stream.
 *
 */
@Component
@Primary
class CompositeGroupCodeChangedPort(
    private val delegates: ObjectProvider<GroupCodeChangedPort>,
) : GroupCodeChangedPort {
    /**
     * Forward a join-code change notification to every other [GroupCodeChangedPort] bean.
     *
     * @param groupId          group whose join code changed.
     * @param refreshSplitter  whether clients should also refresh the split-debt widget.
     */
    override fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean) {
        delegates.orderedStream().filter { it !== this }.forEach { it.onGroupCodeChanged(groupId, refreshSplitter) }
    }
}
